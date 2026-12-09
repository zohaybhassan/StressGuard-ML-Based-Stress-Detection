import { expect, test } from "@playwright/test";

const token = "a".repeat(64);

test.use({ userAgent: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36" });

for (const colorScheme of ["light", "dark"] as const) {
  test(`invitation offers the installed Android app and readable brand colors in ${colorScheme} mode`, async ({ page }, testInfo) => {
    await page.emulateMedia({ colorScheme });
    await page.goto(`/invite/${token}`);
    await expect(page.getByRole("heading", { name: "Sign in to review your invitation" })).toBeVisible();

    const appLink = page.getByRole("link", { name: "Open in StressGuard app" });
    await expect(appLink).toHaveAttribute("href", new RegExp(`^intent://stressguard-web\\.vercel\\.app/invite/${token}#Intent;scheme=https;package=app\\.stressguard\\.mobile;`));
    await expect(page.getByRole("link", { name: "Continue on web" })).toHaveAttribute("href", `/auth?next=${encodeURIComponent(`/invite/${token}`)}`);

    const card = page.getByRole("region", { name: "Sign in to review your invitation" });
    await expect(card).toHaveCSS("background-color", "rgb(13, 39, 33)");
    await expect(card).toHaveCSS("color", "rgb(241, 248, 245)");
    await expect(appLink).toHaveCSS("color", "rgb(6, 43, 37)");
    expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(1);
    await page.screenshot({ path: testInfo.outputPath(`invite-${colorScheme}.png`), fullPage: true });
  });
}
