/**
 * Calculates the relative luminance of a sRGB hex color according to WCAG 2.1 specifications.
 * @param hex Color string in #RRGGBB format
 * @returns Luminance value between 0 (black) and 1 (white)
 */
export function getRelativeLuminance(hex: string): number {
  const cleanHex = hex.replace("#", "");
  if (cleanHex.length !== 6) return 0.5;

  const r = parseInt(cleanHex.substring(0, 2), 16) / 255;
  const g = parseInt(cleanHex.substring(2, 4), 16) / 255;
  const b = parseInt(cleanHex.substring(4, 6), 16) / 255;

  const [rLinear, gLinear, bLinear] = [r, g, b].map((val) =>
    val <= 0.03928 ? val / 12.92 : Math.pow((val + 0.055) / 1.055, 2.4)
  );

  return 0.2126 * rLinear + 0.7152 * gLinear + 0.0722 * bLinear;
}

/**
 * Returns either dark text (#111418) or light text (#FFFFFF) depending on which provides
 * better contrast against the background color according to relative luminance.
 */
export function getContrastTextColor(hex: string): string {
  const luminance = getRelativeLuminance(hex);
  // WCAG recommended cutoff: luminance > 0.4 provides better contrast with dark ink
  return luminance > 0.4 ? "#111418" : "#FFFFFF";
}
