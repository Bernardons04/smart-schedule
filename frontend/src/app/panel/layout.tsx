import { createClient } from "@/lib/supabase/server";
import { redirect } from "next/navigation";

export default async function PanelLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  const supabase = await createClient();
  const {
    data: { user },
  } = await supabase.auth.getUser();

  if (!user) {
    redirect("/login");
  }

  return <div className="h-screen flex flex-col bg-[var(--bg)] text-[var(--ink)] overflow-hidden">{children}</div>;
}
