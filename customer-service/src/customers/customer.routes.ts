import { Ajv } from "ajv";
import addFormats from "ajv-formats";
import express, { type Express } from "express";
import {
  invalidRequest,
  type CreateCustomerBody,
  type Customer,
  type CustomerApiError,
  type CustomerList,
} from "./customer.contract.js";
import type { createCustomerService } from "./customer.service.js";

const ajv = new Ajv();
addFormats.default(ajv, ["email"]);

const validateCreateCustomer = ajv.compile<CreateCustomerBody>({
  type: "object",
  additionalProperties: false,
  required: ["name", "email"],
  properties: {
    name: {
      type: "string",
      minLength: 1,
      maxLength: 120,
      pattern: "\\S",
      not: { pattern: "\\u0000" },
    },
    email: { type: "string", maxLength: 254, format: "email" },
  },
});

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
    const { id } = request.params;
    const customerId = Number(id);
    if (!/^\d+$/.test(id) || customerId < 1 || customerId > 2_147_483_647) {
      return response.status(400).json(invalidRequest);
    }

    const result = await service.getById(customerId);
    if (result.outcome === "notFound") {
      return response.status(404).json({
        code: "CUSTOMER_NOT_FOUND",
        errorMessage: "Customer not found.",
      });
    }

    return response.status(200).json(result.customer);
  });
}
