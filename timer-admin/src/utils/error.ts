export interface ErrorInfo {
  message?: string;
  code?: string;
  response?: {
    status?: number;
    data?: { message?: string };
  };
}

export function asErrorInfo(error: unknown): ErrorInfo {
  if (error && typeof error === "object") {
    return error as ErrorInfo;
  }
  return {};
}

export function errorMessage(error: unknown, fallback: string): string {
  const info = asErrorInfo(error);
  return info.response?.data?.message || info.message || fallback;
}

export function errorText(error: unknown): string {
  if (error instanceof Error) return error.message;
  return String(error);
}
