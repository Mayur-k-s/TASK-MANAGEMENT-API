import { create } from 'zustand';

const TOKEN_STORAGE_KEY = 'tasktide_token';

interface AuthState {
  token: string | null;
  setToken: (token: string) => void;
  clearToken: () => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  token: sessionStorage.getItem(TOKEN_STORAGE_KEY),
  setToken: (token) => {
    const trimmed = token.trim();
    if (!trimmed) return;
    sessionStorage.setItem(TOKEN_STORAGE_KEY, trimmed);
    set({ token: trimmed });
  },
  clearToken: () => {
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
    set({ token: null });
  },
}));
