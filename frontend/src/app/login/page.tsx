import { createClient } from "@/lib/supabase/server";
import { redirect } from "next/navigation";
import LoginForm from "./LoginForm";

export default async function LoginPage() {
  const supabase = await createClient();
  const {
    data: { user },
  } = await supabase.auth.getUser();

  if (user) {
    redirect("/panel");
  }

  return (
    <main className="flex-1 flex items-center justify-center p-4">
      <LoginForm />
    </main>
  );
}
