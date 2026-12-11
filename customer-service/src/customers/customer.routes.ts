import type { FastifyInstance } from "fastify";
import { invalidRequest, type CreateCustomerBody, type Customer, type CustomerApiError } from "./customer.contract.js";
import type { createCustomerService } from "./customer.service.js";

export function registerCustomerRoutes(
  app: FastifyInstance,
  service: ReturnType<typeof createCustomerService>,
) {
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
    const result = await service.create(request.body);
    if (result.outcome === "duplicateEmail") {
      return reply.code(409).send({
        code: "EMAIL_ALREADY_EXISTS",
        errorMessage: "A customer with this email already exists.",
      });
    }

    reply.header("Location", `/customers/${result.customer.id}`);
    return reply.code(201).send(result.customer);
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

    const result = await service.getById(customerId);
    if (result.outcome === "notFound") {
      return reply.code(404).send({
        code: "CUSTOMER_NOT_FOUND",
        errorMessage: "Customer not found.",
      });
    }

    return reply.code(200).send(result.customer);
  });
}
