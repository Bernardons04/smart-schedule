import { createClient } from "@/lib/supabase/server";
import { getOrganizations } from "@/lib/api/organizations";
import { PanelShell } from "@/components/panel/PanelShell";
import { notFound, redirect } from "next/navigation";

export default async function OrgShellLayout({
  children,
  params,
}: {
  children: React.ReactNode;
  params: Promise<{ orgId: string }>;
}) {
  const { orgId } = await params;
  const supabase = await createClient();
  const {
    data: { session },
  } = await supabase.auth.getSession();

  if (!session?.access_token) {
    redirect("/login");
  }

  let orgs = [];
  try {
    orgs = await getOrganizations(session.access_token);
  } catch {
    redirect("/panel/new");
  }

  const currentOrg = orgs.find((o) => o.id === orgId);
  if (!currentOrg) {
    notFound();
  }

  const userAvatarUrl =
    (session.user.user_metadata?.avatar_url as string | undefined) ||
    (session.user.user_metadata?.picture as string | undefined) ||
    null;

  return (
    <PanelShell
      currentOrg={currentOrg}
      organizations={orgs}
      userEmail={session.user.email || ""}
      userAvatarUrl={userAvatarUrl}
    >
      {children}
    </PanelShell>
  );
}
