"use client";
import { create } from "zustand";
import { persist } from "zustand/middleware";

type Settings = {
  quietMode: boolean;
  setQuietMode: (v: boolean) => void;
};

export const useSettings = create<Settings>()(
  persist(
    (set) => ({
      quietMode: false,
      setQuietMode: (quietMode) => set({ quietMode }),
    }),
    { name: "edity-settings" },
  ),
);
