export function demoPassword(): string {
  const value = process.env.E2E_DEMO_PASSWORD;
  if (!value) {
    throw new Error('Set E2E_DEMO_PASSWORD to the DEMO_PASSWORD the backend was started with');
  }
  return value;
}
