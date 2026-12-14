import "@testing-library/jest-dom/vitest";
import { beforeEach, describe, expect, it } from "vitest";
import { attributionFromUrl, captureAttribution, storedAttribution } from "../attribution";

describe("atribución de campaña (US6)", () => {
  beforeEach(() => sessionStorage.clear());

  it("captura utm_* y fbclid de la URL", () => {
    expect(attributionFromUrl("?utm_source=facebook&utm_campaign=123&utm_content=456&fbclid=abc&otro=x")).toEqual({
      utmSource: "facebook",
      utmCampaign: "123",
      utmContent: "456",
      fbclid: "abc",
    });
    expect(attributionFromUrl("?q=lampara")).toBeNull();
  });

  it("persiste en sessionStorage y recorta a 255 caracteres", () => {
    captureAttribution(`?utm_source=facebook&utm_term=${"x".repeat(300)}`);
    const guardada = storedAttribution();
    expect(guardada?.utmSource).toBe("facebook");
    expect(guardada?.utmTerm).toHaveLength(255);
  });

  it("una URL sin parámetros no sobrescribe la atribución guardada", () => {
    captureAttribution("?utm_source=facebook&utm_campaign=123");
    captureAttribution("");
    captureAttribution("?q=lampara");
    expect(storedAttribution()).toEqual({ utmSource: "facebook", utmCampaign: "123" });
  });

  it("ignora datos guardados corruptos", () => {
    sessionStorage.setItem("novashop.attribution", "{no es json");
    expect(storedAttribution()).toBeUndefined();
  });
});
