export interface AppUiConfig {
  modelEndpoint?: string;
  releaseSummaryEnabled: boolean;
  systemAssistantEnabled: boolean;
  title: string;
  subtitle: string | null;
  defaultTitle: string;
  defaultBranch: string;
}
