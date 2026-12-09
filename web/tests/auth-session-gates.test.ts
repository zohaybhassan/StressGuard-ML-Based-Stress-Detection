import type { User } from "@supabase/supabase-js";
import { beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({
  createClient: vi.fn(),
  getUser: vi.fn(),
  from: vi.fn(),
  select: vi.fn(),
  eq: vi.fn(),
  maybeSingle: vi.fn(),
}));

vi.mock("@/lib/supabase/server", () => ({
  createSupabaseServerClient: mocks.createClient,
}));

import { getCurrentUser } from "@/lib/auth/get-current-user";
import { getPasswordGate } from "@/lib/auth/password-gate";

const emailUser: User = {
  id: "fixture-email-user",
  aud: "authenticated",
  created_at: "2026-12-09T00:00:00Z",
  app_metadata: { provider: "email", providers: ["email"] },
  user_metadata: {},
};

beforeEach(() => {
  vi.resetAllMocks();
  mocks.createClient.mockResolvedValue({ auth: { getUser: mocks.getUser }, from: mocks.from });
  mocks.getUser.mockResolvedValue({ data: { user: emailUser }, error: null });
  mocks.from.mockReturnValue({ select: mocks.select });
  mocks.select.mockReturnValue({ eq: mocks.eq });
  mocks.eq.mockReturnValue({ maybeSingle: mocks.maybeSingle });
  mocks.maybeSingle.mockResolvedValue({ data: { password_set: true }, error: null });
});

describe("getCurrentUser", () => {
  it("reports missing server configuration", async () => {
    mocks.createClient.mockResolvedValue(null);

    await expect(getCurrentUser()).resolves.toEqual({ configured: false, user: null });
  });

  it("returns a validated signed-in user", async () => {
    await expect(getCurrentUser()).resolves.toEqual({ configured: true, user: emailUser });
  });

  it("discards a user value when Auth returns an error", async () => {
    mocks.getUser.mockResolvedValue({ data: { user: emailUser }, error: new Error("Auth unavailable") });

    await expect(getCurrentUser()).resolves.toEqual({ configured: true, user: null });
  });
});

describe("getPasswordGate", () => {
  it("reports missing server configuration without querying profiles", async () => {
    mocks.createClient.mockResolvedValue(null);

    await expect(getPasswordGate()).resolves.toEqual({ configured: false, user: null, passwordSet: true });
    expect(mocks.from).not.toHaveBeenCalled();
  });

  it.each([null, new Error("Auth unavailable")])("skips the profile lookup without a valid user (%s)", async (error) => {
    mocks.getUser.mockResolvedValue({ data: { user: null }, error });

    await expect(getPasswordGate()).resolves.toEqual({ configured: true, user: null, passwordSet: true });
    expect(mocks.from).not.toHaveBeenCalled();
  });

  it("requires password setup for an email account whose password has not been set", async () => {
    mocks.maybeSingle.mockResolvedValue({ data: { password_set: false }, error: null });

    await expect(getPasswordGate()).resolves.toEqual({ configured: true, user: emailUser, passwordSet: false });
    expect(mocks.from).toHaveBeenCalledWith("profiles");
    expect(mocks.select).toHaveBeenCalledWith("password_set");
    expect(mocks.eq).toHaveBeenCalledWith("id", emailUser.id);
  });

  it("allows an email account with a completed password", async () => {
    await expect(getPasswordGate()).resolves.toEqual({ configured: true, user: emailUser, passwordSet: true });
  });

  it("allows a Google-authenticated fixture without a separate app password", async () => {
    const googleUser: User = {
      ...emailUser,
      app_metadata: { provider: "google", providers: ["google"] },
    };
    mocks.getUser.mockResolvedValue({ data: { user: googleUser }, error: null });
    mocks.maybeSingle.mockResolvedValue({ data: { password_set: false }, error: null });

    await expect(getPasswordGate()).resolves.toEqual({ configured: true, user: googleUser, passwordSet: true });
  });

  it("preserves the compatibility behavior for an older backend without password_set", async () => {
    mocks.maybeSingle.mockResolvedValue({ data: null, error: { code: "42703", message: "Column unavailable" } });

    await expect(getPasswordGate()).resolves.toEqual({ configured: true, user: emailUser, passwordSet: true });
  });
});
