"use client";
import { openDB, type DBSchema, type IDBPDatabase } from "idb";
import type { Project, StyleCard } from "./types";

// Everything lives on the phone. Nothing is stored on a server.
interface EdityDB extends DBSchema {
  projects: { key: string; value: Project; indexes: { byUpdated: number } };
  styleCards: { key: string; value: StyleCard };
  aiCache: { key: string; value: { key: string; value: unknown; createdAt: number } };
}

let dbPromise: Promise<IDBPDatabase<EdityDB>> | null = null;

export function getDB() {
  if (!dbPromise) {
    dbPromise = openDB<EdityDB>("edity", 1, {
      upgrade(db) {
        const projects = db.createObjectStore("projects", { keyPath: "id" });
        projects.createIndex("byUpdated", "updatedAt");
        db.createObjectStore("styleCards", { keyPath: "id" });
        db.createObjectStore("aiCache", { keyPath: "key" });
      },
    });
  }
  return dbPromise;
}

export async function listProjects(): Promise<Project[]> {
  const db = await getDB();
  const all = await db.getAllFromIndex("projects", "byUpdated");
  return all.reverse();
}

export async function saveProject(p: Project) {
  const db = await getDB();
  await db.put("projects", { ...p, updatedAt: Date.now() });
}

export async function deleteProject(id: string) {
  const db = await getDB();
  await db.delete("projects", id);
}

/** Wipes projects, style cards, AI cache and every video file in OPFS. */
export async function clearAllStorage() {
  const db = await getDB();
  await Promise.all([db.clear("projects"), db.clear("styleCards"), db.clear("aiCache")]);
  if (navigator.storage?.getDirectory) {
    const root = await navigator.storage.getDirectory();
    // @ts-expect-error: entries() is not in every TS DOM lib yet
    for await (const [name] of root.entries()) {
      await root.removeEntry(name, { recursive: true });
    }
  }
}
