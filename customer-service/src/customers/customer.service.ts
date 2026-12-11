import type { AccountClient } from "./account.client.js";
import type { CreateCustomerBody, Customer, CustomerAccounts, CustomerId } from "./customer.contract.js";
import type { CustomerRepository } from "./customer.repository.js";

type CreateCustomerResult =
  | { outcome: "created"; customer: Customer }
  | { outcome: "duplicateEmail" };

type GetCustomerResult =
  | { outcome: "found"; customer: Customer }
  | { outcome: "notFound" };

export function createCustomerService(repository: CustomerRepository, accounts: AccountClient) {
  return {
    async create({ name, email, initialAccountType }: CreateCustomerBody): Promise<CreateCustomerResult> {
      const pending = await repository.reserve({ name: name.trim(), email, initialAccountType });
      if (!pending) {
        return { outcome: "duplicateEmail" };
      }

      await accounts.provision(pending.id, pending.accountId, initialAccountType);
      const customer = await repository.complete(pending.id);
      if (!customer) {
        return { outcome: "duplicateEmail" };
      }
      return { outcome: "created", customer };
    },

    async getById(id: CustomerId): Promise<GetCustomerResult> {
      const customer = await repository.findById(id);
      if (!customer) {
        return { outcome: "notFound" };
      }
      return { outcome: "found", customer };
    },

    list(): Promise<Customer[]> {
      return repository.findAll();
    },

    async listAccounts(id: CustomerId): Promise<CustomerAccounts | undefined> {
      const customer = await repository.findById(id);
      return customer ? accounts.list(id) : undefined;
    },
  };
}
