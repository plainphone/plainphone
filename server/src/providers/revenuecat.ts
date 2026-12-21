// SPDX-License-Identifier: Apache-2.0
//
// The one RevenueCat call the server makes: deleting a household's customer when the household is
// deleted (docs/account-deletion.md). The app user id in RevenueCat is the household id.

export interface RevenueCatApi {
  /** Deletes the customer and its purchase history in RevenueCat. A customer that does not exist counts as deleted. */
  deleteCustomer(appUserId: string): Promise<void>;
}

export class HttpRevenueCat implements RevenueCatApi {
  constructor(
    private readonly apiKey: string,
    private readonly projectId: string,
    private readonly http: typeof fetch = fetch,
  ) {}

  async deleteCustomer(appUserId: string): Promise<void> {
    const url = `https://api.revenuecat.com/v2/projects/${encodeURIComponent(this.projectId)}/customers/${encodeURIComponent(appUserId)}`;
    const response = await this.http(url, {
      method: "DELETE",
      redirect: "error",
      signal: AbortSignal.timeout(5_000),
      headers: { authorization: `Bearer ${this.apiKey}` },
    });
    // Never log RevenueCat's body: it can echo the customer.
    if (!response.ok && response.status !== 404) throw new Error(`revenuecat customer delete failed with ${response.status}`);
  }
}
