import type { operations } from "../generated/openapi.js";

type CreateCustomerOperation = operations["createCustomer"];
type GetCustomerOperation = operations["getCustomerById"];
type ListCustomersOperation = operations["listCustomers"];

export type CreateCustomerBody = CreateCustomerOperation["requestBody"]["content"]["application/json"];
export type Customer = GetCustomerOperation["responses"][200]["content"]["application/json"];
export type CustomerList = ListCustomersOperation["responses"][200]["content"]["application/json"];
export type CustomerAccounts = operations["listCustomerAccounts"]["responses"][200]["content"]["application/json"];
export type CustomerId = GetCustomerOperation["parameters"]["path"]["id"];
export type CustomerApiError = GetCustomerOperation["responses"][400]["content"]["application/json"];

export const invalidRequest: CustomerApiError = {
  code: "VALIDATION_ERROR",
  errorMessage: "The request contains invalid fields.",
};
