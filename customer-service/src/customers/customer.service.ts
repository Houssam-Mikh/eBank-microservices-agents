import type { CreateCustomerBody, Customer, CustomerId } from "./customer.contract.js";
import type { CustomerRepository } from "./customer.repository.js";

type CreateCustomerResult =
  | { outcome: "created"; customer: Customer }
  | { outcome: "duplicateEmail" };

type GetCustomerResult =
  | { outcome: "found"; customer: Customer }
  | { outcome: "notFound" };

export function createCustomerService(repository: CustomerRepository) {
  return {
    async create({ name, email }: CreateCustomerBody): Promise<CreateCustomerResult> {
      const customer = await repository.insert({ name: name.trim(), email });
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
  };
}
