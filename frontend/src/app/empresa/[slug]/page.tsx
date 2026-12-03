import { permanentRedirect } from "next/navigation";

export default async function LegacyEmpresaRedirectPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  permanentRedirect(`/schedule/${slug}`);
}
