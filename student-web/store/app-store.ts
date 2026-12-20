"use client";

import { create } from "zustand";
import { persist, createJSONStorage } from "zustand/middleware";
import type { Lang } from "@/lib/i18n";

export type User = {
  userId: string;
  email: string;
  displayName?: string;
  roles: string[];
  permissions: string[];
  preferredVersion?: string;
};

type State = {
  user: User | null;
  language: Lang;
  hydrated: boolean;
  authReady: boolean;
  setUser: (u: User | null) => void;
  setLanguage: (l: Lang) => void;
  setHydrated: (v: boolean) => void;
  setAuthReady: (v: boolean) => void;
  clear: () => void;
};

export const useAppStore = create<State>()(
  persist(
    (set) => ({
      user: null,
      language: "bn",
      hydrated: false,
      authReady: false,
      setUser: (user) => set({ user }),
      setLanguage: (language) => {
        if (typeof window !== "undefined") {
          localStorage.setItem("hsc_language", language);
        }
        set({ language });
      },
      setHydrated: (hydrated) => set({ hydrated }),
      setAuthReady: (authReady) => set({ authReady }),
      clear: () => set({ user: null }),
    }),
    {
      name: "hsc-student-state",
      storage: createJSONStorage(() => localStorage),
      skipHydration: true,
      partialize: (s) => ({ user: s.user, language: s.language }),
      onRehydrateStorage: () => (state) => {
        state?.setHydrated(true);
      },
    }
  )
);
