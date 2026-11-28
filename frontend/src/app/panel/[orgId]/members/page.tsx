"use client";

import { useEffect } from "react";
import { useParams, useRouter } from "next/navigation";

export default function MembersRedirectPage() {
  const params = useParams();
  const router = useRouter();
  const orgId = params.orgId as string;

  useEffect(() => {
    if (orgId) {
      router.replace(`/panel/${orgId}/professionals`);
    }
  }, [orgId, router]);

  return (
    <div className="flex items-center justify-center min-h-[50vh]">
      <div className="w-6 h-6 border-2 border-[var(--brand)] border-t-transparent rounded-full animate-spin" />
    </div>
  );
}
