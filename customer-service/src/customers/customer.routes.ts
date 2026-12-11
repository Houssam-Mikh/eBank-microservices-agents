import { Ajv } from "ajv";
import addFormats from "ajv-formats";
import express, { type Express } from "express";
import {
  invalidRequest,
  type CreateCustomerBody,
  type Customer,
  type CustomerAccounts,
  type CustomerApiError,
  type CustomerList,
} from "./customer.contract.js";
import type { createCustomerService } from "./customer.service.js";

const ajv = new Ajv();
addFormats.default(ajv, ["email"]);

const validateCreateCustomer = ajv.compile<CreateCustomerBody>({
  type: "object",
  additionalProperties: false,
  required: ["name", "email", "initialAccountType"],
  properties: {
    name: {
      type: "string",
      minLength: 1,
      maxLength: 120,
      pattern: "\\S",
      not: { pattern: "\\u0000" },
    },
    email: { type: "string", maxLength: 254, format: "email" },
    initialAccountType: { type: "string", enum: ["CURRENT_ACCOUNT", "SAVING_ACCOUNT"] },
  },
});

function parseCustomerId(id: string) {
  const value = Number(id);
  return /^\d+$/.test(id) && value >= 1 && value <= 2_147_483_647 ? value : undefined;
}

const customerNotFound: CustomerApiError = {
  code: "CUSTOMER_NOT_FOUND",
  errorMessage: "Customer not found.",
};

export function registerCustomerRoutes(
  app: Express,
  service: ReturnType<typeof createCustomerService>,
) {
  app.post<Record<string, never>, Customer | CustomerApiError, unknown>(
    "/customers",
    express.json({ limit: 1_048_576 }),
    async (request, response) => {
      if (request.is(["application/json", "text/plain"]) === false) {
        return response.status(415).json(invalidRequest);
      }
      if (!validateCreateCustomer(request.body)) {
        return response.status(400).json(invalidRequest);
      }

      const result = await service.create(request.body);
      if (result.outcome === "duplicateEmail") {
        return response.status(409).json({
          code: "EMAIL_ALREADY_EXISTS",
          errorMessage: "A customer with this email already exists.",
        });
      }

      return response.location(`/customers/${result.customer.id}`).status(201).json(result.customer);
    },
  );

  app.get<Record<string, never>, CustomerList | CustomerApiError>("/customers", async (_request, response) => {
    const customers = await service.list();
    return response.status(200).json(customers);
  });

  app.get<{ id: string }, Customer | CustomerApiError>("/customers/:id", async (request, response) => {
    const customerId = parseCustomerId(request.params.id);
    if (customerId === undefined) {
      return response.status(400).json(invalidRequest);
    }

    const result = await service.getById(customerId);
    if (result.outcome === "notFound") {
      return response.status(404).json(customerNotFound);
    }

    return response.status(200).json(result.customer);
  });

  app.get<{ id: string }, CustomerAccounts | CustomerApiError>("/customers/:id/accounts", async (request, response) => {
    const customerId = parseCustomerId(request.params.id);
    if (customerId === undefined) {
      return response.status(400).json(invalidRequest);
    }
    const accounts = await service.listAccounts(customerId);
    if (!accounts) {
      return response.status(404).json(customerNotFound);
    }
    return response.status(200).json(accounts);
  });
}
