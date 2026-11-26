import { createClient } from "@/lib/supabase/server";
import { getOrganizations } from "@/lib/api/organizations";
import { Sidebar } from "@/components/panel/Sidebar";
import { Header } from "@/components/panel/Header";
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

  return (
    <div className="flex-1 flex flex-col min-h-screen">
      <Header
        currentOrg={currentOrg}
        organizations={orgs}
        userEmail={session.user.email || ""}
      />
      <div className="flex-1 flex">
        <Sidebar />
        <main className="flex-1 p-6 overflow-y-auto">{children}</main>
      </div>
    </div>
  );
}
