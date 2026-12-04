"use server";

import { createHash, randomBytes } from "node:crypto";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { z } from "zod";

import { createSupabaseServerClient } from "@/lib/supabase/server";

export type InviteActionState = {
  status: "idle" | "error" | "success";
  message: string;
  invitePath?: string;
};

const inviteSchema = z.object({
  email: z.string().trim().email().transform((value) => value.toLowerCase()),
  relationship: z.enum(["family", "clinician"]),
  duration: z.coerce.number().int().refine((value) => value === 7 || value === 30),
});

export async function createInviteAction(
  _previous: InviteActionState,
  formData: FormData,
): Promise<InviteActionState> {
  const parsed = inviteSchema.safeParse({
    email: formData.get("email"),
    relationship: formData.get("relationship"),
    duration: formData.get("duration"),
  });
  if (!parsed.success) {
    return { status: "error", message: "Enter a valid email and choose an access period." };
  }

  const client = await createSupabaseServerClient();
  if (!client) return { status: "error", message: "Sharing is unavailable. Try again later." };
  const { data: { user } } = await client.auth.getUser();
  if (!user) return { status: "error", message: "Your session expired. Sign in again." };
  if (parsed.data.email === user.email?.toLowerCase()) {
    return { status: "error", message: "You already have access to your own dashboard." };
  }

  const now = Date.now();
  const token = randomBytes(32).toString("hex");
  const tokenHash = createHash("sha256").update(token).digest("hex");
  const { error } = await client.from("dashboard_share_invites").insert({
    owner_id: user.id,
    recipient_email: parsed.data.email,
    relationship: parsed.data.relationship,
    token_hash: tokenHash,
    invite_expires_at: new Date(now + 48 * 60 * 60 * 1000).toISOString(),
    access_duration_days: parsed.data.duration,
  });
  if (error) return { status: "error", message: "The invitation could not be created. Try again." };

  revalidatePath("/sharing");
  return {
    status: "success",
    message: "Invitation created. Copy the link now; it is shown only once and expires in 48 hours.",
    invitePath: `/invite/${token}`,
  };
}

export async function revokeInviteAction(formData: FormData) {
  const id = formData.get("id");
  if (typeof id !== "string") redirect("/sharing?status=error");
  const client = await createSupabaseServerClient();
  if (!client) redirect("/sharing?status=error");
  const { data: { user } } = await client.auth.getUser();
  if (!user) redirect("/auth?next=%2Fsharing");
  const { data, error } = await client.rpc("revoke_dashboard_invite", { p_invite_id: id });
  if (error || !data) redirect("/sharing?status=error");
  revalidatePath("/sharing");
  redirect("/sharing?status=invite-revoked");
}

export async function revokeShareAction(formData: FormData) {
  const id = formData.get("id");
  if (typeof id !== "string") redirect("/sharing?status=error");
  const client = await createSupabaseServerClient();
  if (!client) redirect("/sharing?status=error");
  const { data: { user } } = await client.auth.getUser();
  if (!user) redirect("/auth?next=%2Fsharing");
  const { data, error } = await client.rpc("revoke_dashboard_share", { p_share_id: id });
  if (error || !data) redirect("/sharing?status=error");
  revalidatePath("/sharing");
  revalidatePath(`/sharing/${id}`);
  redirect("/sharing?status=access-revoked");
}

export async function leaveShareAction(formData: FormData) {
  const id = formData.get("id");
  if (typeof id !== "string") redirect("/sharing?status=error");
  const client = await createSupabaseServerClient();
  if (!client) redirect("/sharing?status=error");
  const { data: { user } } = await client.auth.getUser();
  if (!user) redirect("/auth?next=%2Fsharing");
  const { data, error } = await client.rpc("leave_dashboard_share", { p_share_id: id });
  if (error || !data) redirect("/sharing?status=error");
  revalidatePath("/sharing");
  revalidatePath(`/sharing/${id}`);
  redirect("/sharing?status=left");
}

export async function acceptInviteAction(formData: FormData) {
  const token = formData.get("token");
  if (typeof token !== "string" || !/^[0-9a-f]{64}$/.test(token)) {
    redirect("/sharing?status=invalid-invite");
  }
  const client = await createSupabaseServerClient();
  if (!client) redirect("/sharing?status=error");
  const { data: { user } } = await client.auth.getUser();
  if (!user) redirect("/auth?next=%2Fsharing");
  const hash = createHash("sha256").update(token).digest("hex");
  const { data, error } = await client.rpc("accept_dashboard_share", { p_token_hash: hash });
  if (error || !data) redirect("/sharing?status=invalid-invite");
  revalidatePath("/sharing");
  redirect(`/sharing?view=${data}`);
}
