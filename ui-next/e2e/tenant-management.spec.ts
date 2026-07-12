import { expect, test } from "@playwright/test";
import { mockCommonApis } from "./helpers/mockApi";

test("switching tenants changes subsequent backend request headers", async ({
  page,
}) => {
  await page.addInitScript(() => {
    window.localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "acme" }),
    );
  });

  await mockCommonApis(page);

  const observedTenants: string[] = [];
  await page.route("**/api/tenants**", async (route) => {
    const tenantId = route.request().headers()["x-tenant-id"] ?? "";
    observedTenants.push(tenantId);
    await route.fulfill({
      json: {
        totalHits: tenantId === "beta" ? 1 : 2,
        results:
          tenantId === "beta"
            ? [{ id: "beta", name: "Beta data" }]
            : [
                { id: "acme", name: "Acme" },
                { id: "beta", name: "Beta" },
              ],
      },
    });
  });

  await page.goto("/tenants");
  await expect(page.getByText("Acme", { exact: true })).toBeVisible();
  await expect(page.getByText("Beta", { exact: true })).toBeVisible();
  expect(observedTenants).toContain("acme");

  const betaRow = page.getByRole("row", { name: /Beta/ });
  await betaRow.getByRole("button", { name: "Switch" }).click();
  await expect(betaRow).toContainText("Active");

  await expect
    .poll(() =>
      page.evaluate(() =>
        JSON.parse(window.localStorage.getItem("userSettings") ?? "{}"),
      ),
    )
    .toMatchObject({ activeTenantId: "beta" });

  await page.getByRole("button", { name: "Search", exact: true }).click();
  await expect(page.getByText("Beta data", { exact: true })).toBeVisible();
  await expect.poll(() => observedTenants.at(-1)).toBe("beta");
});
