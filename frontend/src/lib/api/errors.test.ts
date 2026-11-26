import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { ApiError, isApiError, ProblemDetail } from "./errors";
import { fetchWithAuth } from "./organizations";

describe("ApiError and fetchWithAuth error handling", () => {
  it("should create ApiError with status, detail, title and preserve message", () => {
    const problem: ProblemDetail = {
      type: "about:blank",
      title: "Conflict",
      status: 409,
      detail: "The selected time slot is already reserved",
    };

    const err = new ApiError(409, problem);

    assert.equal(err.name, "ApiError");
    assert.equal(err.status, 409);
    assert.equal(err.title, "Conflict");
    assert.equal(err.detail, "The selected time slot is already reserved");
    assert.equal(err.message, "The selected time slot is already reserved");
    assert.equal(isApiError(err), true);
  });

  it("should use title as message if detail is missing", () => {
    const problem: ProblemDetail = {
      title: "Unprocessable Entity",
      status: 422,
    };

    const err = new ApiError(422, problem);
    assert.equal(err.status, 422);
    assert.equal(err.message, "Unprocessable Entity");
    assert.equal(isApiError(err), true);
  });

  it("should use fallback message if problem detail and title are absent", () => {
    const err = new ApiError(401, null, "Sessão expirada");
    assert.equal(err.status, 401);
    assert.equal(err.message, "Sessão expirada");
    assert.equal(isApiError(err), true);
  });

  it("should identify non-ApiError correctly with isApiError", () => {
    assert.equal(isApiError(new Error("regular error")), false);
    assert.equal(isApiError({ status: 409 }), false);
    assert.equal(isApiError(null), false);
    assert.equal(isApiError(undefined), false);
  });

  it("fetchWithAuth should throw ApiError with status 409 and problem detail", async () => {
    const originalFetch = global.fetch;
    try {
      global.fetch = async () =>
        new Response(
          JSON.stringify({
            title: "Conflict",
            status: 409,
            detail: "Horário já ocupado",
          }),
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          }
        );

      let caughtError: unknown = null;
      try {
        await fetchWithAuth("/test-endpoint", "fake-token");
      } catch (e) {
        caughtError = e;
      }

      assert.ok(isApiError(caughtError), "Error must be instance of ApiError");
      if (isApiError(caughtError)) {
        assert.equal(caughtError.status, 409);
        assert.equal(caughtError.detail, "Horário já ocupado");
        assert.equal(caughtError.title, "Conflict");
      }
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("fetchWithAuth should throw ApiError with status 422 on business rule violation", async () => {
    const originalFetch = global.fetch;
    try {
      global.fetch = async () =>
        new Response(
          JSON.stringify({
            title: "Unprocessable Entity",
            status: 422,
            detail: "Deadline de cancelamento expirado",
          }),
          {
            status: 422,
            headers: { "Content-Type": "application/problem+json" },
          }
        );

      let caughtError: unknown = null;
      try {
        await fetchWithAuth("/test-endpoint", "fake-token");
      } catch (e) {
        caughtError = e;
      }

      assert.ok(isApiError(caughtError));
      if (isApiError(caughtError)) {
        assert.equal(caughtError.status, 422);
        assert.equal(caughtError.detail, "Deadline de cancelamento expirado");
      }
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("fetchWithAuth should throw ApiError with status 401 on unauthorized", async () => {
    const originalFetch = global.fetch;
    try {
      global.fetch = async () =>
        new Response(
          JSON.stringify({
            title: "Unauthorized",
            status: 401,
            detail: "Token expired or invalid",
          }),
          {
            status: 401,
            headers: { "Content-Type": "application/problem+json" },
          }
        );

      let caughtError: unknown = null;
      try {
        await fetchWithAuth("/test-endpoint", "fake-token");
      } catch (e) {
        caughtError = e;
      }

      assert.ok(isApiError(caughtError));
      if (isApiError(caughtError)) {
        assert.equal(caughtError.status, 401);
        assert.equal(caughtError.detail, "Token expired or invalid");
      }
    } finally {
      global.fetch = originalFetch;
    }
  });
});
