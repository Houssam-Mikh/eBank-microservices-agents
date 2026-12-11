import Fastify from "fastify";
import type { Pool } from "pg";
import type { CreateCustomerBody, Customer, CustomerApiError } from "./contract.js";
import { findCustomer, insertCustomer } from "./customer-repository.js";

const invalidRequest: CustomerApiError = {
  code: "VALIDATION_ERROR",
  errorMessage: "The request contains invalid fields.",
};

export function createApp(database: Pool, logger = false) {
  const app = Fastify({
    logger,
    ajv: { customOptions: { coerceTypes: false, removeAdditional: false } },
  });

  app.setErrorHandler((error, request, reply) => {
    if (error instanceof Error && "statusCode" in error &&
        typeof error.statusCode === "number" && error.statusCode >= 400 && error.statusCode < 500) {
      return reply.code(error.statusCode).send(invalidRequest);
    }

    request.log.error({ err: error }, "Customer request failed");
    const body: CustomerApiError = {
      code: "INTERNAL_ERROR",
      errorMessage: "The request could not be completed.",
    };
    return reply.code(500).send(body);
  });

  app.post<{
    Body: CreateCustomerBody;
    Reply: { 201: Customer; 409: CustomerApiError };
  }>("/customers", {
    schema: {
      body: {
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
      },
    },
  }, async (request, reply) => {
    const { name, email } = request.body;
    const customer = await insertCustomer(database, { name: name.trim(), email });
    if (!customer) {
      return reply.code(409).send({
        code: "EMAIL_ALREADY_EXISTS",
        errorMessage: "A customer with this email already exists.",
      });
    }

    reply.header("Location", `/customers/${customer.id}`);
    return reply.code(201).send(customer);
  });

  app.get<{
    Params: { id: string };
    Reply: { 200: Customer; 400: CustomerApiError; 404: CustomerApiError };
  }>("/customers/:id", async (request, reply) => {
    const { id } = request.params;
    const customerId = Number(id);
    if (!/^\d+$/.test(id) || customerId < 1 || customerId > 2_147_483_647) {
      return reply.code(400).send(invalidRequest);
    }

    const customer = await findCustomer(database, customerId);
    if (!customer) {
      return reply.code(404).send({
        code: "CUSTOMER_NOT_FOUND",
        errorMessage: "Customer not found.",
      });
    }

    return reply.code(200).send(customer);
  });

  return app;
}
