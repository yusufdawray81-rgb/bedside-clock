"use client";
// Video files live in OPFS: private to this app, on this phone.

async function dirFor(path: string, create: boolean) {
  const parts = path.split("/");
  const name = parts.pop()!;
  let dir = await navigator.storage.getDirectory();
  for (const p of parts) dir = await dir.getDirectoryHandle(p, { create });
  return { dir, name };
}

/** Copies a picked file in, streaming, so big clips never sit in memory. */
export async function saveToOpfs(path: string, file: Blob, onBytes?: (n: number) => void) {
  const { dir, name } = await dirFor(path, true);
  const writable = await (await dir.getFileHandle(name, { create: true })).createWritable();
  const counter = new TransformStream<Uint8Array, Uint8Array>({
    transform(chunk, controller) {
      onBytes?.(chunk.byteLength);
      controller.enqueue(chunk);
    },
  });
  await file.stream().pipeThrough(counter as ReadableWritablePair<Uint8Array, Uint8Array>).pipeTo(writable);
}

export async function readFromOpfs(path: string): Promise<File> {
  const { dir, name } = await dirFor(path, false);
  return (await dir.getFileHandle(name)).getFile();
}

export async function removeFromOpfs(path: string) {
  try {
    const { dir, name } = await dirFor(path, false);
    await dir.removeEntry(name, { recursive: true });
  } catch (e) {
    if (!(e instanceof DOMException && e.name === "NotFoundError")) throw e;
  }
}
