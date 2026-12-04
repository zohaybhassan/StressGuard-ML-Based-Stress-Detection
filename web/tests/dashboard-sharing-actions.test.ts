import { createHash } from "node:crypto";

import { beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({
  createClient: vi.fn(),
  getUser: vi.fn(),
  insert: vi.fn(),
  revalidatePath: vi.fn(),
}));

vi.mock("next/cache", () => ({ revalidatePath: mocks.revalidatePath }));
vi.mock("next/navigation", () => ({ redirect: vi.fn() }));
vi.mock("@/lib/supabase/server", () => ({ createSupabaseServerClient: mocks.createClient }));

import { createInviteAction } from "@/app/(protected)/sharing/actions";

function form(email: string) {
  const data = new FormData();
  data.set("email", email);
  data.set("relationship", "family");
  data.set("duration", "7");
  return data;
}

describe("dashboard invitation creation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.getUser.mockResolvedValue({ data: { user: { id: "owner-1", email: "owner@example.com" } } });
    mocks.insert.mockResolvedValue({ error: null });
    mocks.createClient.mockResolvedValue({
      auth: { getUser: mocks.getUser },
      from: () => ({ insert: mocks.insert }),
    });
  });

  it("stores a token hash and returns the raw token only in the one-time link", async () => {
    const result = await createInviteAction({ status: "idle", message: "" }, form(" Recipient@Example.com "));

    expect(result.status).toBe("success");
    const token = result.invitePath?.split("/").at(-1);
    expect(token).toMatch(/^[0-9a-f]{64}$/);
    expect(mocks.insert).toHaveBeenCalledWith(expect.objectContaining({
      recipient_email: "recipient@example.com",
      token_hash: createHash("sha256").update(token!).digest("hex"),
      access_duration_days: 7,
    }));
    expect(JSON.stringify(mocks.insert.mock.calls[0][0])).not.toContain(token);
  });

  it("refuses to invite the owner email", async () => {
    const result = await createInviteAction({ status: "idle", message: "" }, form("OWNER@example.com"));

    expect(result.status).toBe("error");
    expect(mocks.insert).not.toHaveBeenCalled();
  });
});
