import { type NextRequest, NextResponse } from "next/server";
import { createClient } from "@/lib/supabase/server";

/**
 * Validates the `next` redirect path to prevent Open Redirect attacks.
 * Only internal, relative paths starting with a single '/' are permitted.
 */
function sanitizeNextPath(rawNext: string | null): string {
  if (!rawNext) return "/panel";

  const trimmed = rawNext.trim();

  // Must begin with a single slash, not double slash or backslash
  if (!trimmed.startsWith("/") || trimmed.startsWith("//") || trimmed.startsWith("/\\")) {
    return "/panel";
  }

  // Must not contain scheme colon before the query or fragment
  const pathWithoutQuery = trimmed.split("?")[0].split("#")[0];
  if (pathWithoutQuery.includes(":")) {
    return "/panel";
  }

  return trimmed;
}

export async function GET(request: NextRequest) {
  const requestUrl = new URL(request.url);
  const code = requestUrl.searchParams.get("code");
  // searchParams.get already delivers decoded string, sanitize directly
  const nextParam = requestUrl.searchParams.get("next");
  const targetPath = sanitizeNextPath(nextParam);

  if (code) {
    const supabase = await createClient();
    const { error } = await supabase.auth.exchangeCodeForSession(code);
    if (!error) {
      return NextResponse.redirect(new URL(targetPath, request.url));
    }
  }

  // Return the user to login with error instruction
  return NextResponse.redirect(new URL("/login?error=auth_callback_failed", request.url));
}
