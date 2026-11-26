import { createClient } from "@/lib/supabase/server";
import { getOrganizations } from "@/lib/api/organizations";
import { redirect } from "next/navigation";

export default async function PanelPage() {
  const supabase = await createClient();
  const {
    data: { session },
  } = await supabase.auth.getSession();

  if (!session?.access_token) {
    redirect("/login");
  }

  try {
    const orgs = await getOrganizations(session.access_token);
    if (!orgs || orgs.length === 0) {
      redirect("/panel/new");
    }
    redirect(`/panel/${orgs[0].id}`);
  } catch {
    redirect("/panel/new");
  }
}
