const MIN_CHARACTERS = 15;
const MAX_CHARACTERS = 64;
const MAX_BYTES = 72;

// Same rules and messages as the backend PasswordPolicy (the common-password
// list is only checked on the server).
export function passwordProblem(password: string): string | null {
  const characters = [...password].length;
  if (characters < MIN_CHARACTERS) {
    return `A password tem de ter pelo menos ${MIN_CHARACTERS} caracteres`;
  }
  if (characters > MAX_CHARACTERS) {
    return `A password não pode ter mais de ${MAX_CHARACTERS} caracteres`;
  }
  if (new TextEncoder().encode(password).length > MAX_BYTES) {
    return `A password não pode ter mais de ${MAX_BYTES} bytes`;
  }
  return null;
}
