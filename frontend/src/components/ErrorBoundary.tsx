import { Component, type ErrorInfo, type ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { Panel } from "@/components/lupus";
import { useI18n } from "@/i18n";

type Props = { children: ReactNode };
type State = { failed: boolean };

/**
 * Catches render errors below it. It has to be a class: React has no hook for componentDidCatch.
 * Layout keys it by pathname, so the error state clears when the user navigates away.
 */
export class ErrorBoundary extends Component<Props, State> {
  state: State = { failed: false };

  static getDerivedStateFromError(): State {
    return { failed: true };
  }

  componentDidCatch(error: unknown, info: ErrorInfo) {
    console.error("Page crashed", error, info.componentStack);
  }

  render() {
    return this.state.failed ? <ErrorPanel /> : this.props.children;
  }
}

function ErrorPanel() {
  const { t } = useI18n();
  return (
    <Panel className="flex flex-col items-center gap-4 text-center">
      <h2 className="font-lf-heading text-xl font-semibold text-lf-rubric">{t("shell.error.title")}</h2>
      <Button onClick={() => window.location.reload()}>{t("shell.error.reload")}</Button>
    </Panel>
  );
}
