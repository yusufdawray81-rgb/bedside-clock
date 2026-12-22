import { Suspense } from "react";
import { ProjectScreen } from "@/components/ProjectScreen";

export default function ProjectPage() {
  return (
    <Suspense>
      <ProjectScreen />
    </Suspense>
  );
}
