import type { CreateCustomerBody, CustomerAccounts, CustomerId } from "./customer.contract.js";

export interface AccountClient {
  provision(customerId: CustomerId, accountId: string, type: CreateCustomerBody["initialAccountType"]): Promise<void>;
  list(customerId: CustomerId): Promise<CustomerAccounts>;
}

export class AccountServiceError extends Error {
  constructor(readonly status: 409 | 503, options?: ErrorOptions) {
    super("Account service request failed", options);
  }
}

export function createAccountClient(baseUrl: string): AccountClient {
  async function request(path: string, options?: RequestInit): Promise<unknown> {
    try {
      const response = await fetch(new URL(path, baseUrl), {
        ...options,
        signal: AbortSignal.timeout(5_000),
      });
      if (!response.ok) {
        throw new AccountServiceError(response.status === 409 ? 409 : 503);
      }
      return await response.json();
    } catch (error) {
      if (error instanceof AccountServiceError) throw error;
      throw new AccountServiceError(503, { cause: error });
    }
  }

  return {
    async provision(customerId, accountId, type) {
      const account = await request("/accounts/internal/initial-account", {
        method: "PUT",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ customerId, accountId, type }),
      });
      if (!account || typeof account !== "object" || !("id" in account) || account.id !== accountId ||
          !("customerId" in account) || account.customerId !== customerId) {
        throw new AccountServiceError(503);
      }
    },

    async list(customerId) {
      const accounts = await request(`/accounts?customerId=${customerId}`);
      if (!Array.isArray(accounts)) throw new AccountServiceError(503);
      return accounts;
    },
  };
}
