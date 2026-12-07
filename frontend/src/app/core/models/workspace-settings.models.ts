export type WorkspaceSettingsSource = 'APPLICATION_PROPERTIES' | 'WORKSPACE_SETTINGS';

export type IntegrationId = 'jira' | 'confluence' | 'gitLab' | 'configDriftViewerGitLab' | 'elasticsearch' | 'dynatrace';
export interface IntegrationAuthSource {
  selection: string;
  defaultMethod: string | null;
  activeMethod: string | null;
}

export interface WorkspaceSettingsResponse {
  domainMethods: string[];
  authentication: Record<IntegrationId, IntegrationAuthSource>;
  workspaceEnabled: boolean;
  settingsPath: string;
  values: WorkspaceSettingsValues;
}

export interface WorkspaceSettingsValues {
  appUi: WorkspaceSettingsAppUi;
  copilot: WorkspaceSettingsCopilot;
  jira: WorkspaceSettingsJira;
  confluence: WorkspaceSettingsConfluence;
  gitLab: WorkspaceSettingsGitLab;
  configDriftViewerGitLab: WorkspaceSettingsConfigDriftViewerGitLab;
  elasticsearch: WorkspaceSettingsElasticsearch;
  dynatrace: WorkspaceSettingsDynatrace;
}

export interface WorkspaceSettingsAppUi {
  title: WorkspaceSettingsField;
}

export interface WorkspaceSettingsCopilot {
  localGithubToken: WorkspaceSettingsField;
}

export interface WorkspaceSettingsJira {
  baseUrl: WorkspaceSettingsField;
  token: WorkspaceSettingsField;
}

export interface WorkspaceSettingsConfluence {
  baseUrl: WorkspaceSettingsField;
  token: WorkspaceSettingsField;
}

export interface WorkspaceSettingsGitLab {
  baseUrl: WorkspaceSettingsField;
  group: WorkspaceSettingsField;
  token: WorkspaceSettingsField;
}

export interface WorkspaceSettingsConfigDriftViewerGitLab {
  baseUrl: WorkspaceSettingsField;
  token: WorkspaceSettingsField;
}

export interface WorkspaceSettingsElasticsearch {
  baseUrl: WorkspaceSettingsField;
  kibanaSpaceId: WorkspaceSettingsField;
  indexPattern: WorkspaceSettingsField;
  authorizationHeader: WorkspaceSettingsField;
}

export interface WorkspaceSettingsDynatrace {
  baseUrl: WorkspaceSettingsField;
  apiToken: WorkspaceSettingsField;
}

export interface WorkspaceSettingsField {
  propertyKey: string;
  value: string;
  applicationValue: string;
  workspaceValue: string | null;
  source: WorkspaceSettingsSource;
  secret: boolean;
}

export interface WorkspaceSettingsUpdateRequest {
  authentication: Partial<Record<IntegrationId, string>>;
  appUi: {
    title: string;
  };
  copilot: {
    localGithubToken: string;
  };
  jira: {
    baseUrl: string;
    token: string;
  };
  confluence: {
    baseUrl: string;
    token: string;
  };
  gitLab: {
    baseUrl: string;
    group: string;
    token: string;
  };
  configDriftViewerGitLab: {
    baseUrl: string;
    token: string;
  };
  elasticsearch: {
    baseUrl: string;
    kibanaSpaceId: string;
    indexPattern: string;
    authorizationHeader: string;
  };
  dynatrace: {
    baseUrl: string;
    apiToken: string;
  };
}
