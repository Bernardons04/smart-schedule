"use client";

import { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { RotateCcw, X, Check, Image as ImageIcon } from "lucide-react";
import { Button } from "@/components/ui/Button";

interface BannerFocusEditorProps {
  imageFile: File;
  isOpen: boolean;
  onClose: () => void;
  onConfirm: (croppedBlob: Blob) => void;
}

/**
 * Calculates the crop box coordinates and canvas output dimensions in 4:1 aspect ratio
 * with clamp boundary protection and strict no-upscaling.
 */
export function calculateBannerCrop(
  naturalWidth: number,
  naturalHeight: number,
  focusX: number, // 0.0 to 1.0
  focusY: number  // 0.0 to 1.0
) {
  const targetRatio = 4.0; // 4:1

  // 1. Calculate max possible crop box inside original image maintaining 4:1 ratio
  let srcW: number;
  let srcH: number;

  if (naturalWidth / naturalHeight >= targetRatio) {
    srcH = naturalHeight;
    srcW = Math.round(srcH * targetRatio);
  } else {
    srcW = naturalWidth;
    srcH = Math.round(srcW / targetRatio);
  }

  // 2. Ideal center based on focal point
  const cx = focusX * naturalWidth;
  const cy = focusY * naturalHeight;

  const idealSrcX = cx - srcW / 2;
  const idealSrcY = cy - srcH / 2;

  // 3. Clamp inside image bounds [0, naturalWidth - srcW], [0, naturalHeight - srcH]
  const srcX = Math.max(0, Math.min(idealSrcX, naturalWidth - srcW));
  const srcY = Math.max(0, Math.min(idealSrcY, naturalHeight - srcH));

  // 4. Output resolution with strict prevention of upscaling
  const MAX_WIDTH = 1920;
  const scale = Math.min(1.0, MAX_WIDTH / srcW);
  const dstW = Math.round(srcW * scale);
  const dstH = Math.round(dstW / targetRatio);

  return {
    srcX,
    srcY,
    srcW,
    srcH,
    dstW,
    dstH,
  };
}

/**
 * Calculates the exact rendered content rectangle of an image displayed with `object-fit: contain`
 * inside a container.
 */
export function calculateObjectContainRect(
  containerWidth: number,
  containerHeight: number,
  naturalWidth: number,
  naturalHeight: number
) {
  if (containerWidth <= 0 || containerHeight <= 0 || naturalWidth <= 0 || naturalHeight <= 0) {
    return { left: 0, top: 0, width: containerWidth, height: containerHeight };
  }

  const containerRatio = containerWidth / containerHeight;
  const imageRatio = naturalWidth / naturalHeight;

  let width = containerWidth;
  let height = containerHeight;
  let left = 0;
  let top = 0;

  if (imageRatio > containerRatio) {
    // Letterbox on top and bottom (black bars vertically)
    width = containerWidth;
    height = containerWidth / imageRatio;
    left = 0;
    top = (containerHeight - height) / 2;
  } else {
    // Pillarbox on left and right (black bars horizontally)
    height = containerHeight;
    width = containerHeight * imageRatio;
    left = (containerWidth - width) / 2;
    top = 0;
  }

  return { left, top, width, height };
}

/**
 * Calculates CSS background-size and background-position percentages so that a container
 * simulating a viewport displays EXACTLY the sub-rectangle of the 4:1 crop with `object-fit: cover; center`.
 *
 * @param viewportRatio Ratio of viewport width to height (e.g. 5.625 for desktop, 2.03125 for mobile)
 * @param crop The calculated 4:1 crop
 * @param naturalWidth Original image width
 * @param naturalHeight Original image height
 */
export function calculatePreviewStyles(
  viewportRatio: number,
  crop: { srcX: number; srcY: number; srcW: number; srcH: number },
  naturalWidth: number,
  naturalHeight: number
) {
  const cropRatio = 4.0; // 4:1

  let subW = crop.srcW;
  let subH = crop.srcH;

  if (viewportRatio >= cropRatio) {
    // Viewport is wider than 4:1 (e.g. desktop 5.63:1): uses 100% crop width, cuts top/bottom symmetrically
    subW = crop.srcW;
    subH = crop.srcW / viewportRatio;
  } else {
    // Viewport is narrower than 4:1 (e.g. mobile 2.03:1): uses 100% crop height, cuts sides symmetrically
    subH = crop.srcH;
    subW = crop.srcH * viewportRatio;
  }

  // The center of this sub-rectangle is the center of the clamped 4:1 crop
  const cropCenterX = crop.srcX + crop.srcW / 2;
  const cropCenterY = crop.srcY + crop.srcH / 2;

  const subX = cropCenterX - subW / 2;
  const subY = cropCenterY - subH / 2;

  // CSS background-size: percentage of original image dimensions relative to the visible sub-rectangle
  const bgSizeX = (naturalWidth / subW) * 100;
  const bgSizeY = (naturalHeight / subH) * 100;

  // CSS background-position: percentage offset for (subX, subY)
  // formula: pos% = (subX / (naturalWidth - subW)) * 100
  const denomX = naturalWidth - subW;
  const posX = denomX > 0 ? (subX / denomX) * 100 : 50;

  const denomY = naturalHeight - subH;
  const posY = denomY > 0 ? (subY / denomY) * 100 : 50;

  return {
    backgroundSize: `${bgSizeX.toFixed(3)}% ${bgSizeY.toFixed(3)}%`,
    backgroundPosition: `${posX.toFixed(3)}% ${posY.toFixed(3)}%`,
  };
}

export function BannerFocusEditor({
  imageFile,
  isOpen,
  onClose,
  onConfirm,
}: BannerFocusEditorProps) {
  const [imageUrl, setImageUrl] = useState<string | null>(null);
  const [naturalDimensions, setNaturalDimensions] = useState<{ width: number; height: number } | null>(null);
  const [focus, setFocus] = useState<{ x: number; y: number }>({ x: 0.5, y: 0.5 });
  const [isDragging, setIsDragging] = useState(false);
  const [processing, setProcessing] = useState(false);
  const [renderedImageRect, setRenderedImageRect] = useState<{ left: number; top: number; width: number; height: number }>({
    left: 0,
    top: 0,
    width: 0,
    height: 0,
  });

  const containerRef = useRef<HTMLDivElement>(null);

  // Load image object URL
  useEffect(() => {
    if (!imageFile) return;
    const url = URL.createObjectURL(imageFile);
    setImageUrl(url);

    const img = new Image();
    img.onload = () => {
      setNaturalDimensions({ width: img.naturalWidth, height: img.naturalHeight });
    };
    img.src = url;

    return () => {
      URL.revokeObjectURL(url);
    };
  }, [imageFile]);

  // Update rendered image bounds inside object-contain container on resize
  const measureRenderedImage = useCallback(() => {
    if (!containerRef.current || !naturalDimensions) return;
    const containerRect = containerRef.current.getBoundingClientRect();
    const rect = calculateObjectContainRect(
      containerRect.width,
      containerRect.height,
      naturalDimensions.width,
      naturalDimensions.height
    );
    setRenderedImageRect(rect);
  }, [naturalDimensions]);

  useEffect(() => {
    measureRenderedImage();
    window.addEventListener("resize", measureRenderedImage);
    return () => window.removeEventListener("resize", measureRenderedImage);
  }, [measureRenderedImage]);

  // Handle pointer/touch focal positioning relative strictly to the rendered image bounds
  const updateFocalPoint = useCallback(
    (clientX: number, clientY: number) => {
      if (!containerRef.current || renderedImageRect.width <= 0 || renderedImageRect.height <= 0) return;
      const containerRect = containerRef.current.getBoundingClientRect();

      // Pointer position relative to container
      const pointerXInContainer = clientX - containerRect.left;
      const pointerYInContainer = clientY - containerRect.top;

      // Pointer position relative to rendered image content
      const pointerXInImage = pointerXInContainer - renderedImageRect.left;
      const pointerYInImage = pointerYInContainer - renderedImageRect.top;

      // Normalized coordinates within the actual image bounds [0.0, 1.0]
      const x = Math.max(0, Math.min(1, pointerXInImage / renderedImageRect.width));
      const y = Math.max(0, Math.min(1, pointerYInImage / renderedImageRect.height));

      setFocus({ x, y });
    },
    [renderedImageRect]
  );

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    e.preventDefault();
    setIsDragging(true);
    updateFocalPoint(e.clientX, e.clientY);
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!isDragging) return;
    updateFocalPoint(e.clientX, e.clientY);
  };

  const handlePointerUp = () => {
    setIsDragging(false);
  };

  const handleReset = () => {
    setFocus({ x: 0.5, y: 0.5 });
  };

  const crop = useMemo(() => {
    if (!naturalDimensions) return null;
    return calculateBannerCrop(naturalDimensions.width, naturalDimensions.height, focus.x, focus.y);
  }, [naturalDimensions, focus]);

  // Preview styles for desktop and mobile reflecting exact 4:1 crop with clamp
  const desktopPreviewStyle = useMemo(() => {
    if (!crop || !naturalDimensions) return {};
    return calculatePreviewStyles(5.625, crop, naturalDimensions.width, naturalDimensions.height);
  }, [crop, naturalDimensions]);

  const mobilePreviewStyle = useMemo(() => {
    if (!crop || !naturalDimensions) return {};
    return calculatePreviewStyles(2.03125, crop, naturalDimensions.width, naturalDimensions.height);
  }, [crop, naturalDimensions]);

  const handleGenerate = async () => {
    if (!naturalDimensions || !imageUrl || !crop) return;

    setProcessing(true);
    try {
      const canvas = document.createElement("canvas");
      canvas.width = crop.dstW;
      canvas.height = crop.dstH;
      const ctx = canvas.getContext("2d");

      if (!ctx) {
        throw new Error("Não foi possível inicializar o contexto 2D do Canvas.");
      }

      ctx.imageSmoothingEnabled = true;
      ctx.imageSmoothingQuality = "high";

      const img = new Image();
      img.crossOrigin = "anonymous";
      await new Promise<void>((resolve, reject) => {
        img.onload = () => resolve();
        img.onerror = () => reject(new Error("Falha ao carregar a imagem para processamento no Canvas."));
        img.src = imageUrl;
      });

      ctx.drawImage(
        img,
        crop.srcX,
        crop.srcY,
        crop.srcW,
        crop.srcH,
        0,
        0,
        crop.dstW,
        crop.dstH
      );

      canvas.toBlob(
        (blob) => {
          if (blob) {
            onConfirm(blob);
          } else {
            canvas.toBlob(
              (jpegBlob) => {
                if (jpegBlob) onConfirm(jpegBlob);
                setProcessing(false);
              },
              "image/jpeg",
              0.9
            );
            return;
          }
          setProcessing(false);
        },
        "image/webp",
        0.9
      );
    } catch (err) {
      console.error("Erro no processamento do banner:", err);
      setProcessing(false);
    }
  };

  if (!isOpen || !imageUrl) return null;

  // Active crop box pixel rectangle relative to container, positioned on the rendered image
  let cropBoxStyle = { left: 0, top: 0, width: 0, height: 0 };
  let focalPointStyle = { left: 0, top: 0 };

  if (naturalDimensions && renderedImageRect.width > 0 && renderedImageRect.height > 0 && crop) {
    const scaleX = renderedImageRect.width / naturalDimensions.width;
    const scaleY = renderedImageRect.height / naturalDimensions.height;

    cropBoxStyle = {
      left: renderedImageRect.left + crop.srcX * scaleX,
      top: renderedImageRect.top + crop.srcY * scaleY,
      width: crop.srcW * scaleX,
      height: crop.srcH * scaleY,
    };

    focalPointStyle = {
      left: renderedImageRect.left + focus.x * renderedImageRect.width,
      top: renderedImageRect.top + focus.y * renderedImageRect.height,
    };
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-xs p-4 animate-in fade-in duration-150">
      <div className="bg-[var(--surface)] border border-[var(--line)] w-full max-w-4xl rounded-[16px] overflow-hidden shadow-2xl flex flex-col max-h-[92vh]">
        {/* Header */}
        <div className="px-6 py-4 border-b border-[var(--line)] flex items-center justify-between bg-[var(--bg)]">
          <div>
            <h2 className="text-base font-bold text-[var(--ink)] flex items-center gap-2">
              <ImageIcon size={18} className="text-[var(--brand)]" />
              <span>Ajustar Enquadramento do Banner</span>
            </h2>
            <p className="text-xs text-[var(--muted)] mt-0.5">
              Arraste o ponto focal sobre a imagem para definir a área de maior destaque do banner.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-[8px] text-[var(--muted)] hover:text-[var(--ink)] hover:bg-[var(--line)] transition cursor-pointer"
          >
            <X size={18} />
          </button>
        </div>

        {/* Body Content */}
        <div className="p-6 overflow-y-auto space-y-6 flex-1">
          {/* Main Interactive Focal Picker */}
          <div>
            <div className="flex items-center justify-between mb-2">
              <span className="text-xs font-bold text-[var(--ink)]">
                Clique ou arraste o círculo para reposicionar o foco
              </span>
              <button
                type="button"
                onClick={handleReset}
                className="inline-flex items-center gap-1.5 text-xs text-[var(--brand)] hover:underline font-semibold cursor-pointer"
              >
                <RotateCcw size={12} />
                <span>Restaurar centro</span>
              </button>
            </div>

            <div
              ref={containerRef}
              onPointerDown={handlePointerDown}
              onPointerMove={handlePointerMove}
              onPointerUp={handlePointerUp}
              className="relative w-full aspect-[16/9] max-h-[320px] bg-black/90 rounded-[12px] overflow-hidden cursor-crosshair select-none border border-[var(--line)] flex items-center justify-center touch-none"
            >
              {/* Original image */}
              <img
                src={imageUrl}
                alt="Original"
                onLoad={measureRenderedImage}
                className="w-full h-full object-contain pointer-events-none"
              />

              {/* Crop bounding box simulation overlay positioned exactly on top of rendered image */}
              {crop && renderedImageRect.width > 0 && (
                <div
                  style={{
                    left: `${cropBoxStyle.left}px`,
                    top: `${cropBoxStyle.top}px`,
                    width: `${cropBoxStyle.width}px`,
                    height: `${cropBoxStyle.height}px`,
                  }}
                  className="absolute border-2 border-white/90 shadow-[0_0_0_9999px_rgba(0,0,0,0.55)] pointer-events-none transition-all duration-75"
                >
                  {/* Safe zone overlay inside crop box: 50.8% width, 71.1% height */}
                  <div
                    style={{
                      width: "50.8%",
                      height: "71.1%",
                      left: "24.6%",
                      top: "14.45%",
                    }}
                    className="absolute border border-dashed border-emerald-400 bg-emerald-500/10 flex items-center justify-center text-[10px] text-emerald-300 font-bold tracking-wider uppercase pointer-events-none select-none"
                  >
                    <span className="bg-black/60 px-1.5 py-0.5 rounded">Área Segura</span>
                  </div>
                </div>
              )}

              {/* Focal point indicator aligned strictly within rendered image bounds */}
              {renderedImageRect.width > 0 && (
                <div
                  style={{
                    left: `${focalPointStyle.left}px`,
                    top: `${focalPointStyle.top}px`,
                  }}
                  className="absolute w-7 h-7 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white bg-blue-500/80 shadow-lg flex items-center justify-center pointer-events-none transition-all duration-75"
                >
                  <div className="w-2 h-2 rounded-full bg-white" />
                </div>
              )}
            </div>
            <p className="text-[11px] text-[var(--muted)] mt-1.5">
              Dimensão recomendada: 1920 × 1080 px (16:9). A moldura tracejada verde representa a área visível tanto em desktop quanto em smartphones.
            </p>
          </div>

          {/* Dual Live Previews reflecting EXACT 4:1 clamped crop output */}
          <div className="space-y-3">
            <span className="text-xs font-bold text-[var(--ink)] block">
              Pré-visualização simultânea do resultado final
            </span>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              {/* Desktop Simulation (~5.63:1 aspect ratio) */}
              <div className="md:col-span-8 space-y-1.5">
                <div className="flex items-center justify-between text-[11px] font-semibold text-[var(--muted)]">
                  <span>Desktop (~5.6:1 - 256px de altura)</span>
                  <span className="text-[10px]">Corte nas margens superior e inferior</span>
                </div>
                <div className="w-full aspect-[5.63/1] rounded-[8px] overflow-hidden border border-[var(--line)] bg-black/20 relative shadow-xs">
                  <div
                    style={{
                      backgroundImage: `url(${imageUrl})`,
                      backgroundRepeat: "no-repeat",
                      ...desktopPreviewStyle,
                    }}
                    className="w-full h-full transition-all duration-75"
                  />
                </div>
              </div>

              {/* Mobile Simulation (~2.03:1 aspect ratio) */}
              <div className="md:col-span-4 space-y-1.5">
                <div className="flex items-center justify-between text-[11px] font-semibold text-[var(--muted)]">
                  <span>Mobile (~2.0:1 - 192px de altura)</span>
                  <span className="text-[10px]">Corte nas laterais</span>
                </div>
                <div className="w-full aspect-[2.03/1] rounded-[8px] overflow-hidden border border-[var(--line)] bg-black/20 relative shadow-xs">
                  <div
                    style={{
                      backgroundImage: `url(${imageUrl})`,
                      backgroundRepeat: "no-repeat",
                      ...mobilePreviewStyle,
                    }}
                    className="w-full h-full transition-all duration-75"
                  />
                </div>
              </div>
            </div>
          </div>
        </div>

        {/* Footer Actions */}
        <div className="px-6 py-4 border-t border-[var(--line)] bg-[var(--bg)] flex items-center justify-between gap-3">
          <Button variant="ghost" size="sm" onClick={onClose} disabled={processing}>
            Cancelar
          </Button>

          <Button
            variant="primary"
            size="sm"
            onClick={handleGenerate}
            isLoading={processing}
          >
            <Check size={14} className="mr-1.5" />
            <span>Confirmar e Salvar Banner</span>
          </Button>
        </div>
      </div>
    </div>
  );
}
