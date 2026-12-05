import { render, screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { AuthForm } from "@/app/auth/auth-form";

vi.mock("@/app/auth/actions", () => ({
  forgotPasswordAction: vi.fn(),
  initialAuthState: { status: "idle" },
  registerAction: vi.fn(),
  resetPasswordAction: vi.fn(),
  setGooglePasswordAction: vi.fn(),
  signInAction: vi.fn(),
  startGoogleOAuthAction: vi.fn(),
}));

describe("AuthForm", () => {
  it("renders the complete email registration form", () => {
    render(
      <AuthForm configured mode="register" sessionAvailable={false} nextPath="/dashboard" />,
    );

    expect(screen.getByRole("heading", { name: "Create your account" })).toBeInTheDocument();
    expect(screen.getByLabelText("Email address")).toBeInTheDocument();
    expect(screen.getByLabelText("New password")).toHaveAttribute("minLength", "12");
    expect(screen.getByLabelText("Confirm password")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Continue with Google" })).toBeEnabled();
  });

  it("explains when a reset session has expired", () => {
    render(<AuthForm configured mode="reset" sessionAvailable={false} nextPath="/dashboard" />);

    expect(screen.getByText("This secure session is no longer active.")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /request a new reset link/i })).toHaveAttribute(
      "href",
      "/auth?mode=forgot",
    );
  });

  it("keeps an invitation destination through account creation and Google sign in", () => {
    const { container } = render(<AuthForm configured mode="register" sessionAvailable={false} nextPath="/invite/abc" />);

    expect(within(container).getByRole("link", { name: "Sign in" })).toHaveAttribute(
      "href", "/auth?next=%2Finvite%2Fabc",
    );
    expect(container.querySelectorAll('input[name="next"][value="/invite/abc"]')).toHaveLength(2);
  });
});
