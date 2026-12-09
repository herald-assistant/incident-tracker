import { CdkDropList } from '@angular/cdk/drag-drop';
import { ViewportScroller } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideLocationMocks } from '@angular/common/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { By } from '@angular/platform-browser';
import { MatTooltip } from '@angular/material/tooltip';
import { Router, provideRouter } from '@angular/router';
import { vi } from 'vitest';
import {choice} from '../testing/form-controls';

import { App } from './app';
import { routes } from './app.routes';
import { AppShellComponent } from './components/app-shell/app-shell';
import { AssistantConfigurationEditor } from './features/system-assistant/assistant-configuration-editor';
import { AppUiConfigService } from './core/services/app-ui-config.service';
import { FlowExplorerPageComponent } from './features/flow-explorer/pages/flow-explorer-page/flow-explorer-page';
import {
  FlowExplorerEndpointInventoryResponse,
  FlowExplorerSystemOption
} from './features/flow-explorer/models/flow-explorer.models';

const ANALYSIS_GROUP_STORAGE_KEY = 'team-delivery-workspace.sidebar.group.analysis-features.collapsed';
const ANALYSIS_ORDER_STORAGE_KEY = 'team-delivery-workspace.sidebar.group.analysis-features.order';
const PLATFORM_ORDER_STORAGE_KEY = 'team-delivery-workspace.sidebar.group.platform.order';
const SPECIAL_THEMES_DISABLED_KEY = 'team-delivery-workspace.special-themes.disabled';

describe('App', () => {
  beforeEach(async () => {
    window.localStorage.removeItem('team-delivery-workspace.sidebar.collapsed');
    window.localStorage.removeItem(ANALYSIS_GROUP_STORAGE_KEY);
    window.localStorage.removeItem(ANALYSIS_ORDER_STORAGE_KEY);
    window.localStorage.removeItem(PLATFORM_ORDER_STORAGE_KEY);

    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideAnimationsAsync('noop'),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideLocationMocks(),
        provideRouter(routes)
      ]
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('shows System Assistant in shell and overview only when enabled', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);
    await router.navigateByUrl('/'); fixture.detectChanges(); flushUiConfig(http);
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('a.app-shell__nav-item[aria-label="System Assistant"]')).toBeNull();
    expect(compiled.querySelector('.platform-landing__feature-card[href="/system-assistant"]')).toBeNull();
    TestBed.inject(AppUiConfigService).config.update(value => ({ ...value, systemAssistantEnabled: true }));
    fixture.detectChanges();
    expect(compiled.querySelector('a.app-shell__nav-item[aria-label="System Assistant"]')).toBeTruthy();
    expect(compiled.querySelector('.platform-landing__feature-card[href="/system-assistant"]')).toBeTruthy();
    const route = routes.find(item => item.component === AppShellComponent)?.children?.find(item => item.path === 'system-assistant');
    expect(route?.data?.['title']).toBe('System Assistant');
  });

  it('keeps an unsaved System Assistant draft until leaving the route is confirmed', async () => {
    const fixture = TestBed.createComponent(App); const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);
    await router.navigateByUrl('/system-assistant'); fixture.detectChanges(); flushUiConfig(http);
    http.expectOne('/api/system-assistant/configuration').flush({apis: [], profiles: [], skills: [], authProfiles: []});
    http.expectOne('/api/system-assistant/configuration/tools').flush([]);
    http.expectOne('/api/analysis/ai/options').flush({models: []});
    http.match('/api/analysis/ai/provider').forEach(request => request.flush({configured: true}));
    fixture.detectChanges();
    const editor: AssistantConfigurationEditor = fixture.debugElement.query(By.directive(AssistantConfigurationEditor)).componentInstance;
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    try {
      editor.addSkill(); fixture.detectChanges();
      expect(await router.navigateByUrl('/system-assistant?localRunId=chat')).toBe(true);
      expect(confirm).not.toHaveBeenCalled();
      expect(await router.navigateByUrl('/')).toBe(false);
      expect(router.url).toBe('/system-assistant?localRunId=chat');
      expect(editor.configuration().skills).toHaveLength(1);
      confirm.mockReturnValue(true);
      expect(await router.navigateByUrl('/')).toBe(true); expect(confirm).toHaveBeenCalledTimes(2);
    } finally { confirm.mockRestore(); fixture.destroy(); }
  });

  it('renders embedded System Assistant chat outside the application shell', async () => {
    const fixture = TestBed.createComponent(App); const http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/system-assistant/chat'); fixture.detectChanges();
    http.expectOne('/api/system-assistant/configuration/profiles').flush([]);
    http.expectNone('/api/system-assistant/configuration');
    http.expectNone('/api/system-assistant/configuration/tools');
    http.expectOne('/api/analysis/ai/options').flush({defaultModel: 'test-model', models: []});
    http.expectOne('/api/analysis/ai/provider').flush({configured: true, settingsUrl: '/workspace-settings'});
    fixture.detectChanges();
    http.expectOne('/api/analysis/runs').flush({runs: []}); fixture.detectChanges();
    expect(fixture.debugElement.query(By.directive(AppShellComponent))).toBeNull();
    expect(fixture.nativeElement.querySelector('app-assistant-conversation-picker')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.assistant-chat')?.hidden).toBe(true);
    expect(fixture.nativeElement.querySelector('app-analysis-result-tabs')).toBeNull();
    expect(fixture.nativeElement.querySelector('.assistant-configuration')).toBeNull();
    fixture.destroy();
  });

  it('opens a feature from a scrolled Workspace Overview at the top', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const viewport = TestBed.inject(ViewportScroller);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    const getPosition = vi.spyOn(viewport, 'getScrollPosition').mockReturnValue([0, 750]);
    const resetPosition = vi.spyOn(viewport, 'scrollToPosition').mockImplementation(() => {});

    try {
      await router.navigateByUrl('/?special=false');
      expect(resetPosition).not.toHaveBeenCalled();

      await router.navigateByUrl('/incident-analysis');
      expect(resetPosition).toHaveBeenCalledExactlyOnceWith([0, 0], { behavior: 'instant' });
    } finally {
      getPosition.mockRestore();
      resetPosition.mockRestore();
    }
  });

  it('changes the special theme preference through the Workspace Settings URL', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 20));
    window.localStorage.removeItem(SPECIAL_THEMES_DISABLED_KEY);

    try {
      const fixture = TestBed.createComponent(App);
      const router = TestBed.inject(Router);
      const http = TestBed.inject(HttpTestingController);
      const compiled = fixture.nativeElement as HTMLElement;

      await router.navigateByUrl('/');
      fixture.detectChanges();
      flushUiConfig(http, 'CRM Workspace');
      await fixture.whenStable();
      expect(compiled.querySelector('#platformLandingTitle')?.textContent).toContain('Wesołych Świąt!');
      const specialBanner = compiled.querySelector('app-special-theme-banner');
      expect(specialBanner?.querySelector('img')?.getAttribute('src')).toBe(
        'assets/themes/christmas/workspace-overview-banner.jpg'
      );
      expect(compiled.querySelector('.platform-landing__intro')).toBeNull();
      expect(compiled.querySelector('.platform-landing__feature-card[href="/release-summary"]')).toBeNull();
      const wishes = specialBanner?.querySelector('p:last-of-type')?.textContent;
      expect(wishes).toContain('Całemu zespołowi życzymy spokojnych Świąt');
      expect(wishes).toContain('Dziękujemy za współpracę');

      await router.navigateByUrl('/workspace-settings?special=false');
      fixture.detectChanges();
      http.expectOne('/api/workspace/settings').flush(workspaceSettingsResponse());
      await fixture.whenStable();
      expect(compiled.querySelector('#workspaceSettingsAppearanceTitle')).toBeNull();
      expect(document.documentElement.hasAttribute('data-special-theme')).toBe(false);
      expect(window.localStorage.getItem(SPECIAL_THEMES_DISABLED_KEY)).toBe('true');

      await router.navigateByUrl('/workspace-settings');
      await router.navigateByUrl('/workspace-settings?special=invalid');
      await fixture.whenStable();
      expect(document.documentElement.hasAttribute('data-special-theme')).toBe(false);
      expect(window.localStorage.getItem(SPECIAL_THEMES_DISABLED_KEY)).toBe('true');

      await router.navigateByUrl('/workspace-settings?special=true');
      await fixture.whenStable();
      expect(document.documentElement.getAttribute('data-special-theme')).toBe('christmas');
      expect(window.localStorage.getItem(SPECIAL_THEMES_DISABLED_KEY)).toBeNull();

      await router.navigateByUrl('/workspace-settings?special=false');
      await router.navigateByUrl('/?special=true');
      fixture.detectChanges();
      expect(compiled.querySelector('#platformLandingTitle')?.textContent).toContain(
        'Twój osobisty'
      );
      expect(compiled.querySelector('app-special-theme-banner')).toBeNull();
      const standardBanner = compiled.querySelector('.platform-landing__intro');
      expect(standardBanner?.querySelector('.platform-landing__intro-thread')?.getAttribute('aria-hidden'))
        .toBe('true');
      expect(standardBanner?.querySelector('.platform-landing__intro-agent img')?.getAttribute('src'))
        .toBe('assets/brand/main-logo.png');
      expect(standardBanner?.querySelector('.platform-landing__accessible-description')?.textContent)
        .toContain('Odkryję zależności w Twoim systemie.');
      const activeNav = compiled.querySelector('.app-shell__nav-item--active[aria-current="page"]');
      expect(activeNav?.getAttribute('href')).toBe('/');
      http.verify();
    } finally {
      vi.useRealTimers();
      window.localStorage.removeItem(SPECIAL_THEMES_DISABLED_KEY);
    }
  });

  it('should render the platform landing shell on the root route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/');
    fixture.detectChanges();
    flushUiConfig(http, 'Team Delivery Workspace', true);
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const landing = compiled.querySelector<HTMLElement>('app-platform-landing-page');

    const navHeadings = [...compiled.querySelectorAll('.app-shell__nav-heading')];
    expect(navHeadings.map(heading => heading.textContent?.trim())).toEqual([
      'Analysis Features',
      'Platform',
      'Tool Workbench'
    ]);
    expect(landing).not.toBeNull();
    expect(landing?.querySelector('#platformLandingTitle')).not.toBeNull();
    const releaseSummaryCard = landing?.querySelector('.platform-landing__feature-card[href="/release-summary"]');
    expect(releaseSummaryCard?.querySelector('.platform-landing__feature-name')?.textContent?.trim())
      .toBe('Release summary');
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Team Delivery Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb')).toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
    const releaseSummary = compiled.querySelector('a.app-shell__nav-item[aria-label="Release summary"]');
    const entry = releaseSummary?.closest('.app-shell__nav-row');
    expect(entry?.previousElementSibling?.querySelector('a')?.getAttribute('href')).toBe('/change-verification');
    expect(entry?.nextElementSibling?.querySelector('a')?.getAttribute('href')).toBe('/config-drift-viewer');
    expect(releaseSummary?.querySelector('.material-symbols-outlined')?.textContent?.trim()).toBe('deployed_code');
  });

  it('should render Delivery Trends from the Analysis Features navigation', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/delivery-complexity-trends');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="Delivery Trends"]'
    );

    expect(compiled.querySelector('app-delivery-complexity-trends-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Delivery Trends'
    );
    expect(navLink?.getAttribute('aria-current')).toBe('page');
    expect(navLink?.querySelector('.material-symbols-outlined')?.textContent?.trim()).toBe(
      'finance'
    );
    expect(compiled.textContent).toContain('Połącz raporty i zobacz trendy dostaw');
  });

  it('should render the incident analysis shell on the incident analysis route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/incident-analysis');
    fixture.detectChanges();
    flushUiConfig(http);
    http.expectOne('/api/analysis/ai/provider').flush({
      configured: false,
      settingsUrl: '/workspace-settings'
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-analysis-console')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.textContent?.trim()).toBe(
      'Team Delivery Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.getAttribute('href')).toBe('/');
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Incident Analysis'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Incident Analysis'
    );
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
  });

  it.each([true, false])('guides the Incident Analysis form with Elasticsearch enabled=%s', async (enabled) => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);
    const compiled = fixture.nativeElement as HTMLElement;

    await router.navigateByUrl('/incident-analysis');
    fixture.detectChanges();
    flushUiConfig(http);
    http.expectOne('/api/analysis/jobs/input-options').flush({
      elasticsearch: { source: 'ELASTICSEARCH', enabled, disabledReason: null },
      csvUpload: { source: 'CSV_UPLOAD', enabled: true, disabledReason: null }
    });
    http.expectOne('/api/analysis/ai/provider').flush({
      configured: false,
      settingsUrl: '/workspace-settings'
    });
    await fixture.whenStable();

    const description = compiled.querySelector<HTMLTextAreaElement>('#problemDescription')!;
    description.value = 'Lista kontaktów CRM odświeża się z opóźnieniem.';
    description.dispatchEvent(new Event('input', { bubbles: true }));

    const trigger = compiled.querySelector<HTMLButtonElement>('.app-shell__tour-trigger')!;
    trigger.focus();
    trigger.click();
    await fixture.whenStable();

    const tour = document.querySelector<HTMLElement>('app-form-tour')!;
    const next = tour.querySelector<HTMLButtonElement>('.primary-button')!;
    const previous = tour.querySelector<HTMLButtonElement>('.form-tour__actions .secondary-button')!;
    const spotlight = tour.querySelector('.form-tour__spotlight');
    expect(spotlight).not.toBeNull();
    expect(tour.querySelector('h2')?.textContent).toBe(enabled ? 'Correlation ID' : 'CSV file');
    expect(tour.querySelector('.form-tour__progress')?.textContent?.trim())
      .toBe(enabled ? 'Krok 1 z 6' : 'Krok 1 z 5');
    expect(previous.disabled).toBe(true);
    next.click();
    await fixture.whenStable();
    expect(tour.querySelector('h2')?.textContent).toBe(enabled ? 'CSV file' : 'Model i poziom rozumowania');
    expect(tour.querySelector('.form-tour__spotlight')).toBe(spotlight);
    previous.click();
    await fixture.whenStable();
    expect(tour.querySelector('h2')?.textContent).toBe(enabled ? 'Correlation ID' : 'CSV file');

    tour.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', keyCode: 27, bubbles: true }));
    await fixture.whenStable();
    expect(document.querySelector('app-form-tour')).toBeNull();
    expect(document.activeElement).toBe(trigger);
    expect(description.value).toBe('Lista kontaktów CRM odświeża się z opóźnieniem.');
    http.verify();
  });

  it('should render the analysis history shell on the analysis history route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/analysis-history');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/analysis/runs').flush({ runs: [] });
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="Analysis History"]'
    );

    expect(compiled.querySelector('app-analysis-history-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.textContent?.trim()).toBe(
      'CRM Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Analysis History'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Analysis History'
    );
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
    expect(navLink).not.toBeNull();
    expect(compiled.textContent).toContain('No local analyses');
  });

  it('should render the workspace settings shell on the workspace settings route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/workspace-settings');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/workspace/settings').flush(workspaceSettingsResponse());
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="Workspace Settings"]'
    );

    expect(compiled.querySelector('app-workspace-settings-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.textContent?.trim()).toBe(
      'CRM Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Workspace Settings'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Workspace Settings'
    );
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
    expect(navLink).not.toBeNull();
    expect(compiled.textContent).toContain('~/.tdw/settings');
    expect(compiled.textContent).toContain('Copilot');
    expect(compiled.textContent).toContain('Jira');
    expect(compiled.textContent).toContain('Confluence');
    expect(compiled.textContent).toContain('Config Drift GitLab');
    expect(compiled.textContent).toContain('Elasticsearch');
    expect(compiled.textContent).toContain('Dynatrace');
    expect(compiled.querySelector('.workspace-settings-baseline')).toBeNull();
    expect(compiled.textContent).not.toContain('analysis.ai.copilot');
    expect(compiled.textContent).not.toContain('analysis.jira');
    expect(compiled.textContent).not.toContain('analysis.confluence');
    expect(compiled.textContent).not.toContain('analysis.gitlab');
    expect(compiled.textContent).not.toContain('analysis.elasticsearch');
    expect(compiled.textContent).not.toContain('analysis.dynatrace');
    expect(compiled.textContent).not.toContain('application.properties');
    expect(compiled.textContent).not.toContain('Use application.properties');

    const sourceBadges = Array.from(
      compiled.querySelectorAll<HTMLElement>('.workspace-settings-source')
    );
    expect(sourceBadges.map((badge) => badge.textContent?.trim())).toEqual([
      'DEFAULT',
      'CUSTOM',
      'DEFAULT',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'DEFAULT',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'DEFAULT',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM'
    ]);

    const sourceBadgeTooltips = fixture.debugElement
      .queryAll(By.css('.workspace-settings-source'))
      .map((element) => element.injector.get(MatTooltip));
    expect(sourceBadgeTooltips.map((tooltip) => tooltip.message)).toEqual([
      'Default: CRM Workspace',
      '',
      'Default: https://jira.example.com',
      '',
      'Default: https://confluence.example.com',
      '',
      'Default: https://gitlab.example.com',
      'Default: platform/app',
      '',
      'Default: https://runtime-config.crm.example.invalid',
      '',
      'Default: https://elastic.example.com',
      'Default: default',
      'Default: logs-*',
      '',
      'Default: https://dynatrace.example.com',
      ''
    ]);
    expect(sourceBadgeTooltips.map((tooltip) => tooltip.disabled)).toEqual([
      false,
      true,
      false,
      true,
      false,
      true,
      false,
      false,
      true,
      false,
      true,
      false,
      false,
      false,
      true,
      false,
      true
    ]);

    const resetButtons = Array.from(
      compiled.querySelectorAll<HTMLButtonElement>('.workspace-settings-field-reset-button')
    );
    expect(resetButtons.map((button) => button.getAttribute('aria-label'))).toEqual([
      'Clear fine-grained PAT',
      'Restore default for Jira personal access token',
      'Restore default for Confluence Base URL',
      'Restore default for Confluence personal access token',
      'Restore default for Group',
      'Restore default for Token',
      'Restore default for Config Drift GitLab Base URL',
      'Restore default for Config Drift GitLab token',
      'Restore default for Elasticsearch Base URL',
      'Restore default for Index pattern',
      'Restore default for Authorization header',
      'Restore default for Dynatrace Base URL',
      'Restore default for Dynatrace API token'
    ]);
    expect(
      fixture.debugElement
        .queryAll(By.css('.workspace-settings-field-reset-button'))
        .map((element) => element.injector.get(MatTooltip).message)
    ).toEqual([
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default',
      'Restore default'
    ]);

    const confluenceTokenInput = compiled.querySelector<HTMLInputElement>('#confluenceToken');
    const showConfluenceTokenButton = compiled.querySelector<HTMLButtonElement>(
      'button[aria-label="Show Confluence personal access token"]'
    );
    expect(confluenceTokenInput?.type).toBe('password');
    expect(showConfluenceTokenButton).not.toBeNull();
    showConfluenceTokenButton?.click();
    fixture.detectChanges();
    expect(confluenceTokenInput?.type).toBe('text');
    expect(
      compiled.querySelector('button[aria-label="Hide Confluence personal access token"]')
    ).not.toBeNull();

    const confluenceBaseUrlResetButton = resetButtons.find(
      (button) => button.getAttribute('aria-label') === 'Restore default for Confluence Base URL'
    );
    const groupResetButton = resetButtons.find(
      (button) => button.getAttribute('aria-label') === 'Restore default for Group'
    );
    expect(confluenceBaseUrlResetButton).toBeTruthy();
    expect(groupResetButton).toBeTruthy();
    confluenceBaseUrlResetButton?.click();
    groupResetButton?.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const confluenceBaseUrlInput = compiled.querySelector<HTMLInputElement>('#confluenceBaseUrl');
    const groupInput = compiled.querySelector<HTMLInputElement>('#gitlabGroup');
    const updatedSourceBadges = Array.from(
      compiled.querySelectorAll<HTMLElement>('.workspace-settings-source')
    );
    expect(confluenceBaseUrlInput?.value).toBe('https://confluence.example.com');
    expect(groupInput?.value).toBe('platform/app');
    expect(updatedSourceBadges.map((badge) => badge.textContent?.trim())).toEqual([
      'DEFAULT',
      'CUSTOM',
      'DEFAULT',
      'CUSTOM',
      'DEFAULT',
      'CUSTOM',
      'DEFAULT',
      'DEFAULT',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'DEFAULT',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM',
      'CUSTOM'
    ]);
    expect(compiled.querySelectorAll('.workspace-settings-field-reset-button')).toHaveLength(11);
  });

  it('should render a deep-linked AI Skill in the Platform shell', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/ai-skills/incident-analysis-orchestrator');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/ai/skills').flush({
      contract: 'ai-skills.catalog',
      version: 2,
      mode: 'EDITABLE',
      source: 'COPILOT_RUNTIME',
      skillCount: 1,
      defaultSkillCount: 1,
      customSkillCount: 0,
      skills: [
        {
          name: 'incident-analysis-orchestrator',
          description: 'Coordinates incident analysis.',
          lineCount: 120,
          state: 'DEFAULT',
          restoreAvailable: true
        }
      ]
    });
    http.expectOne('/api/ai/skills/incident-analysis-orchestrator').flush({
      contract: 'ai-skills.detail',
      version: 2,
      mode: 'EDITABLE',
      source: 'COPILOT_RUNTIME',
      name: 'incident-analysis-orchestrator',
      description: 'Coordinates incident analysis.',
      lineCount: 120,
      markdown: '# Runtime guidance',
      rawMarkdown: '---\nname: incident-analysis-orchestrator\n---\n\n# Runtime guidance',
      state: 'DEFAULT',
      restoreAvailable: true
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="AI Skills"]'
    );

    expect(compiled.querySelector('app-ai-skills-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.textContent?.trim()).toBe(
      'CRM Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'AI Skills'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'AI Skills'
    );
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
    expect(navLink?.getAttribute('aria-current')).toBe('page');
    expect(compiled.querySelector('.markdown-content')?.textContent).toContain('Runtime guidance');
  });

  it('opens the AI Models catalog from the Platform sidebar', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    await fixture.whenStable();
    fixture.detectChanges();

    const navLink = (fixture.nativeElement as HTMLElement).querySelector<HTMLAnchorElement>(
      'a.app-shell__nav-item[aria-label="AI Models"]'
    );
    expect(navLink?.getAttribute('href')).toBe('/ai-models');
    const platformGroup = [...(fixture.nativeElement as HTMLElement).querySelectorAll('.app-shell__nav-group')]
      .find((group) => group.querySelector('.app-shell__nav-heading')?.textContent?.trim() === 'Platform');
    const platformItems = [...(platformGroup?.querySelectorAll('.app-shell__nav-label') ?? [])]
      .map((label) => label.textContent?.trim());
    expect(platformItems.slice(-4)).toEqual(['AI Skills', 'AI Models', 'Personalization', 'Authentication']);
    navLink!.click();
    await fixture.whenStable();
    http.expectOne('/api/analysis/ai/options').flush({
      defaultModel: '', defaultReasoningEffort: '', defaultReasoningEfforts: [], models: []
    });
    fixture.detectChanges();

    expect(router.url).toBe('/ai-models');
    expect((fixture.nativeElement as HTMLElement).querySelector('app-ai-models-page')).not.toBeNull();
    expect(navLink?.getAttribute('aria-current')).toBe('page');
  });

  it('keeps domain authentication inherited when saving Copilot and supports a manual override', async () => {
    const fixture = TestBed.createComponent(App);
    const http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/workspace-settings');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    const config = workspaceSettingsResponse();
    const settings = {...config, domainMethods: ['jira.ps1'], authentication: {
      ...(config['authentication'] as Record<string, unknown>),
      jira: {selection: 'AUTO', defaultMethod: 'jira.ps1', activeMethod: 'jira.ps1'}
    }};
    http.expectOne('/api/workspace/settings').flush(settings);
    await fixture.whenStable();
    fixture.detectChanges();
    const root: HTMLElement = fixture.nativeElement;
    expect(root.textContent).toContain('Domenowe · jira (domyślnie)');
    expect(root.querySelector('#jiraToken')).toBeNull();
    const pat = root.querySelector<HTMLInputElement>('#copilotGithubToken')!;
    pat.value = 'github_pat_crm_workspace_token';
    pat.dispatchEvent(new Event('input'));
    const refresh = Array.from(root.querySelectorAll('button')).find(button => button.textContent.trim() === 'Odśwież metody')!;
    refresh.click();
    http.expectOne('/api/workspace/settings').flush({...settings, domainMethods: ['jira.ps1', 'another.ps1']});
    fixture.detectChanges();
    expect(pat.value).toBe('github_pat_crm_workspace_token');
    root.querySelector<HTMLButtonElement>('.workspace-settings-actions button[type="submit"]')!.click();
    const save = http.expectOne('/api/workspace/settings');
    expect(save.request.body.authentication.jira).toBe('AUTO');
    expect(save.request.body.copilot.localGithubToken).toBe(pat.value);
    save.flush(settings);
    flushUiConfig(http, 'CRM Workspace');
    await fixture.whenStable();
    const select = await choice(fixture, 'app-choice-select[label="Źródło poświadczeń"] mat-select');
    await select.clickOptions({text: /^Token ręczny$/});
    fixture.detectChanges();
    expect(root.querySelector('#jiraToken')).not.toBeNull();
  });

  it('should merge defined legacy settings into the form and persist them only on save', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/workspace-settings');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/workspace/settings').flush(workspaceSettingsResponse());
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const fileInput = compiled.querySelector<HTMLInputElement>('input[type="file"]')!;
    const confluenceUrl = compiled.querySelector<HTMLInputElement>('#confluenceBaseUrl')!;
    const confluenceToken = compiled.querySelector<HTMLInputElement>('#confluenceToken')!;
    const jiraUrl = compiled.querySelector<HTMLInputElement>('#jiraBaseUrl')!;
    const currentJiraUrl = jiraUrl.value;

    async function selectJson(json: string): Promise<void> {
      Object.defineProperty(fileInput, 'files', {
        configurable: true,
        value: [{ text: async () => json }]
      });
      fileInput.dispatchEvent(new Event('change'));
      await fixture.whenStable();
      fixture.detectChanges();
    }

    await selectJson(JSON.stringify({
      schema: 'tdw.workspace-settings',
      version: 7,
      confluence: {
        baseUrl: '  https://confluence.new.example.com/  ',
        token: '  crm-confluence-token  ',
        urlPattern: 'ignored'
      },
      jira: { baseUrl: '  ', token: null },
      gitLab: { group: 123 },
      unknownSection: { token: 'ignored' }
    }));

    expect(compiled.querySelector('[role="status"]')?.textContent).toContain('Settings imported');
    expect(confluenceUrl.value).toBe('https://confluence.new.example.com/');
    expect(confluenceToken.value).toBe('crm-confluence-token');
    expect(jiraUrl.value).toBe(currentJiraUrl);
    http.expectNone('/api/workspace/settings');

    await selectJson('{invalid');
    expect(compiled.querySelector('.workspace-settings-panel [role="alert"]')?.textContent)
      .toContain('Could not read the file');
    expect(confluenceUrl.value).toBe('https://confluence.new.example.com/');
    expect(jiraUrl.value).toBe(currentJiraUrl);
    http.expectNone('/api/workspace/settings');

    compiled.querySelector<HTMLButtonElement>('.workspace-settings-actions button[type="submit"]')!.click();

    const updateRequest = http.expectOne(
      (request) => request.method === 'PUT' && request.url === '/api/workspace/settings'
    );
    expect(updateRequest.request.body.confluence).toEqual({
      baseUrl: 'https://confluence.new.example.com/',
      token: 'crm-confluence-token'
    });
    expect(updateRequest.request.body.jira.baseUrl).toBe(currentJiraUrl);
    expect(updateRequest.request.body.unknownSection).toBeUndefined();

    updateRequest.flush(workspaceSettingsResponse());
    flushUiConfig(http, 'CRM Workspace');
    await fixture.whenStable();
    fixture.detectChanges();

    expect(compiled.textContent).toContain('Settings saved.');
  });

  it('should remember a navigation group independently when the shell is recreated', () => {
    const fixture = TestBed.createComponent(AppShellComponent);
    fixture.detectChanges();

    const current = navigationGroups(fixture);
    expect(current.analysis.getAttribute('aria-expanded')).toBe('true');
    expect(current.workbench.getAttribute('aria-expanded')).toBe('true');
    expect(current.analysisList.hidden).toBe(false);

    current.analysis.click();
    fixture.detectChanges();

    expect(current.analysis.getAttribute('aria-expanded')).toBe('false');
    expect(current.analysisList.hidden).toBe(true);
    expect(current.workbench.getAttribute('aria-expanded')).toBe('true');
    expect(window.localStorage.getItem(ANALYSIS_GROUP_STORAGE_KEY)).toBe('true');
    fixture.destroy();

    const reopenedFixture = TestBed.createComponent(AppShellComponent);
    reopenedFixture.detectChanges();

    const reopened = navigationGroups(reopenedFixture);
    expect(reopened.analysis.getAttribute('aria-expanded')).toBe('false');
    expect(reopened.analysisList.hidden).toBe(true);
    expect(reopened.workbench.getAttribute('aria-expanded')).toBe('true');

    reopened.analysis.click();
    reopenedFixture.detectChanges();

    expect(reopened.analysis.getAttribute('aria-expanded')).toBe('true');
    expect(reopened.analysisList.hidden).toBe(false);
    expect(window.localStorage.getItem(ANALYSIS_GROUP_STORAGE_KEY)).toBe('false');
  });

  it('sorts and persists sidebar items within their category', () => {
    const fixture = TestBed.createComponent(AppShellComponent);
    fixture.detectChanges();
    const analysis = sidebarDropList(fixture, 'analysis-features');
    const platform = sidebarDropList(fixture, 'platform');
    const initialPlatform = sidebarLinks(fixture, 'platform');
    const drop = {
      previousIndex: 1,
      currentIndex: 0,
      item: analysis.getSortedItems()[1],
      previousContainer: analysis,
      container: analysis,
      isPointerOverContainer: true,
      distance: { x: 0, y: -40 },
      dropPoint: { x: 0, y: 0 },
      event: new MouseEvent('mouseup')
    };

    analysis.dropped.emit({ ...drop, isPointerOverContainer: false });
    platform.dropped.emit({ ...drop, container: platform });
    expect(window.localStorage.getItem(ANALYSIS_ORDER_STORAGE_KEY)).toBeNull();
    expect(window.localStorage.getItem(PLATFORM_ORDER_STORAGE_KEY)).toBeNull();

    analysis.dropped.emit(drop);
    fixture.detectChanges();
    expect(sidebarLinks(fixture, 'analysis-features').slice(0, 2)).toEqual(['/flow-explorer', '/incident-analysis']);
    expect(sidebarLinks(fixture, 'platform')).toEqual(initialPlatform);
    expect(JSON.parse(window.localStorage.getItem(ANALYSIS_ORDER_STORAGE_KEY)!)).toContain('/release-summary');
    fixture.destroy();

    window.localStorage.setItem('team-delivery-workspace.sidebar.collapsed', 'true');
    const reopened = TestBed.createComponent(AppShellComponent);
    reopened.detectChanges();
    expect(sidebarLinks(reopened, 'analysis-features').slice(0, 2)).toEqual(['/flow-explorer', '/incident-analysis']);
    expect(sidebarDropList(reopened, 'analysis-features').disabled).toBe(true);
  });

  it('restores a saved sidebar order with stale entries and preserves hidden positions when reordering', () => {
    window.localStorage.setItem(ANALYSIS_ORDER_STORAGE_KEY, JSON.stringify([
      '/flow-explorer', '/release-summary', '/removed', '/flow-explorer', null
    ]));
    window.localStorage.setItem(PLATFORM_ORDER_STORAGE_KEY, '{invalid');
    const fixture = TestBed.createComponent(AppShellComponent);
    fixture.detectChanges();
    expect(sidebarLinks(fixture, 'analysis-features').slice(0, 3)).toEqual([
      '/flow-explorer', '/incident-analysis', '/ui-explorer'
    ]);
    expect(sidebarLinks(fixture, 'platform')[0]).toBe('/');

    const link = fixture.debugElement.query(By.css('a.app-shell__nav-item[href="/flow-explorer"]'));
    expect(link.nativeElement.draggable).toBe(false);
    expect(link.nativeElement.getAttribute('aria-keyshortcuts')).toBe('Shift+ArrowUp Shift+ArrowDown');
    link.nativeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown' }));
    fixture.detectChanges();
    expect(sidebarLinks(fixture, 'analysis-features').slice(0, 2)).toEqual(['/flow-explorer', '/incident-analysis']);

    link.nativeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', shiftKey: true }));
    fixture.detectChanges();
    expect(sidebarLinks(fixture, 'analysis-features').slice(0, 2)).toEqual(['/incident-analysis', '/flow-explorer']);

    const config = TestBed.inject(AppUiConfigService).config;
    config.update(value => ({ ...value, systemAssistantEnabled: false, releaseSummaryEnabled: true }));
    fixture.detectChanges();
    expect(sidebarLinks(fixture, 'analysis-features').slice(0, 3)).toEqual([
      '/incident-analysis', '/release-summary', '/flow-explorer'
    ]);
  });

  it('should collapse the left navigation into an icon rail', async () => {
    window.localStorage.setItem(ANALYSIS_GROUP_STORAGE_KEY, 'true');
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const shell = compiled.querySelector('.app-shell');
    const toggle = compiled.querySelector(
      '.app-shell__sidebar-toggle'
    ) as HTMLButtonElement | null;
    const toggleIcon = toggle?.querySelector('.material-symbols-outlined');
    const homeLink = fixture.debugElement.query(
      By.css('a.app-shell__nav-item[aria-label="Workspace Overview"]')
    );
    const homeTooltip = homeLink.injector.get(MatTooltip);
    const disabledItem = fixture.debugElement.query(By.css('.app-shell__disabled-nav-tooltip'));
    const disabledTooltip = disabledItem.injector.get(MatTooltip);

    expect(shell?.classList.contains('app-shell--sidebar-collapsed')).toBe(false);
    expect(toggle?.getAttribute('aria-label')).toBe('Zwiń panel nawigacji');
    expect(toggleIcon?.textContent?.trim()).toBe('dock_to_right');
    expect(homeTooltip.message).toBe('');
    expect(disabledTooltip.message).toBe('Data Diagnostics - coming soon');
    expect(disabledTooltip.position).toBe('right');

    toggle?.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(shell?.classList.contains('app-shell--sidebar-collapsed')).toBe(true);
    expect(compiled.querySelector<HTMLElement>('#sidebar-group-analysis-features')?.hidden).toBe(true);
    expect(compiled.querySelector<HTMLElement>('#sidebar-group-platform')?.hidden).toBe(false);
    expect(compiled.querySelector('.app-shell__sidebar-toggle')).toBeNull();
    const brandToggle = compiled.querySelector(
      '.app-shell__brand-toggle'
    ) as HTMLButtonElement | null;
    expect(brandToggle?.getAttribute('aria-label')).toBe('Rozwiń panel nawigacji');
    expect(brandToggle?.querySelector('.app-shell__brand-toggle-logo')).not.toBeNull();
    expect(brandToggle?.querySelector('.app-shell__brand-toggle-icon')?.textContent?.trim()).toBe(
      'dock_to_right'
    );
    expect(homeTooltip.message).toBe('Workspace Overview');
    expect(homeTooltip.position).toBe('right');
    expect(window.localStorage.getItem('team-delivery-workspace.sidebar.collapsed')).toBe('true');

    brandToggle?.click();
    fixture.detectChanges();

    expect(shell?.classList.contains('app-shell--sidebar-collapsed')).toBe(false);
    expect(shell?.classList.contains('app-shell--sidebar-expanding')).toBe(true);
    expect(compiled.querySelector('.app-shell__brand-toggle')).not.toBeNull();

    await new Promise((resolve) => setTimeout(resolve, 190));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(shell?.classList.contains('app-shell--sidebar-expanding')).toBe(false);
    expect(compiled.querySelector('.app-shell__brand-toggle')).toBeNull();
    expect(compiled.querySelector('.app-shell__sidebar-toggle')).not.toBeNull();
    expect(window.localStorage.getItem('team-delivery-workspace.sidebar.collapsed')).toBe('false');
  });

  it('should render the elastic console shell on the elastic route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/elastic');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-elastic-evidence-console')).not.toBeNull();
    expect(compiled.querySelector('.workbench-header')).toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'POST /api/elasticsearch/logs/*'
    );
    expect(compiled.textContent).toContain('HTTP Call Summary');
    expect(compiled.textContent).not.toContain('Endpoint Inventory');
  });

  it('should render the gitlab console shell on the gitlab route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/gitlab');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-gitlab-evidence-console')).not.toBeNull();
    expect(compiled.querySelector('.workbench-header')).toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'POST /api/gitlab/*'
    );
    expect(compiled.textContent).toContain('Endpoint Inventory');
    expect(compiled.textContent).toContain('Endpoint Use Case Context');
    expect(compiled.textContent).not.toContain('HTTP Call Summary');
  });

  it('should render the jira source console shell on the jira route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/jira');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector('a.app-shell__nav-item[aria-label="Jira Source"]');
    expect(compiled.querySelector('app-jira-source-console')).not.toBeNull();
    expect(compiled.querySelector('.workbench-header')).toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'POST /api/jira/issue/material'
    );
    expect(navLink).not.toBeNull();
    expect(compiled.textContent).toContain('Issue Material');
    expect(compiled.textContent).toContain('Issue key or link');
  });

  it('should render the confluence source console shell on the confluence route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/confluence');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="Confluence Source"]'
    );
    expect(compiled.querySelector('app-confluence-source-console')).not.toBeNull();
    expect(compiled.querySelector('.workbench-header')).toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'POST /api/confluence/page/content'
    );
    expect(navLink).not.toBeNull();
    expect(compiled.textContent).toContain('Page Content');
    expect(compiled.textContent).toContain('Page URL');
  });

  it('opens File Reader in Tool Workbench without AI options or model requests', async () => {
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl('/file-reader');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('app-file-reader-page')).not.toBeNull();
    expect(element.querySelector('a.app-shell__nav-item[aria-label="File Reader"]')).not.toBeNull();
    expect(element.querySelector('.workbench-header')).toBeNull();
    expect(element.querySelector('.app-shell__info-tooltip')?.textContent).toContain('POST /api/files/preview');
    expect(element.textContent).toContain('Załącz pliki');
    expect(element.querySelector('app-ai-execution-controls')).toBeNull();
  });

  it('should redirect the legacy evidence route to elastic', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/evidence');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(router.url).toBe('/elastic');
  });

  it('should render the database console shell on the database route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/database');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-database-console')).not.toBeNull();
    expect(compiled.querySelector('.workbench-header')).toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'POST /api/database/*'
    );
  });

  it('should render the operational context shell on the operational context route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/operational-context');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-context-home-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-trigger')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'Przeglądaj i uzupełniaj katalog systemów'
    );
  });

  it('should render the flow explorer shell on the flow explorer route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/flow-explorer');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/flow-explorer/systems').flush([]);
    http.expectOne('/api/analysis/ai/options').flush({
      defaultModel: 'gpt-5.4',
      defaultReasoningEffort: 'medium',
      defaultReasoningEfforts: ['low', 'medium', 'high'],
      models: []
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="Flow Explorer"]'
    );

    expect(compiled.querySelector('app-flow-explorer-page')).not.toBeNull();
    const breadcrumbLink = compiled.querySelector(
      '.app-shell__breadcrumb-link'
    ) as HTMLAnchorElement | null;
    expect(breadcrumbLink?.textContent?.trim()).toBe('CRM Workspace');
    expect(breadcrumbLink?.getAttribute('href')).toBe('/');
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Flow Explorer'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Flow Explorer'
    );
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
    expect(navLink).not.toBeNull();
    expect(compiled.textContent).toContain('Endpoint documentation workspace');

    breadcrumbLink?.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(router.url).toBe('/');
    expect(compiled.querySelector('app-platform-landing-page')).not.toBeNull();
  });

  it('renders the UI Explorer configuration and guides its initial fields in order', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/ui-explorer');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/ui-explorer/input-options').flush(uiExplorerInputOptions());
    fixture.detectChanges();
    http.expectOne('/api/gitlab/systems/crm-agent-portal/branches').flush({
      systemId: 'crm-agent-portal',
      branches: [{ name: 'main', isDefault: true }],
      truncated: false,
      warnings: []
    });
    http.expectOne((request) => request.url === '/api/ui-explorer/screens').flush(
      uiExplorerScreenCatalog()
    );
    http.expectOne('/api/analysis/ai/options').flush({
      defaultModel: 'crm-doc-model',
      defaultReasoningEffort: 'medium',
      defaultReasoningEfforts: ['low', 'medium'],
      models: []
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector('a.app-shell__nav-item[aria-label="UI Explorer"]');

    expect(compiled.querySelector('app-ui-explorer-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.textContent?.trim()).toBe(
      'CRM Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'UI Explorer'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'UI Explorer'
    );
    expect(navLink).not.toBeNull();
    expect(navLink?.querySelector('.material-symbols-outlined')?.textContent?.trim())
      .toBe('screen_search_desktop');
    expect(compiled.textContent).toContain('Screen documentation workspace');
    expect(compiled.textContent).toContain('Load view inventory');

    const details = compiled.querySelector<HTMLDetailsElement>('.ui-explorer-collapsible')!;
    details.open = false;
    const trigger = compiled.querySelector<HTMLButtonElement>('.app-shell__tour-trigger')!;
    trigger.click();
    await fixture.whenStable();
    expect(details.open).toBe(true);

    const tour = document.querySelector<HTMLElement>('app-form-tour')!;
    const next = tour.querySelector<HTMLButtonElement>('.primary-button')!;
    for (const title of [
      'Application', 'Branch / Ref', 'Load views', 'View', 'Section modes',
      'Model i poziom rozumowania', 'Doprecyzuj oczekiwany opis', 'Run UI Explorer', 'Import'
    ]) {
      expect(tour.querySelector('h2')?.textContent).toBe(title);
      if (title === 'Import') {
        expect(next.textContent?.trim()).toBe('Zakończ');
      }
      next.click();
      await fixture.whenStable();
    }
    expect(document.querySelector('app-form-tour')).toBeNull();
    expect(details.open).toBe(false);
    expect(compiled.querySelector('[data-form-tour="ui-explorer-run"]')?.hasAttribute('disabled')).toBe(true);

    trigger.click();
    await fixture.whenStable();
    expect(document.querySelector('app-form-tour h2')?.textContent).toBe('Application');
    await router.navigateByUrl('/');
    await fixture.whenStable();
    expect(document.querySelector('app-form-tour')).toBeNull();
    expect(compiled.querySelector('.app-shell__tour-trigger')).toBeNull();
    http.verify();
  });

  it('guides UI Explorer users to Operational Context when the frontend catalog is empty', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);
    const compiled = fixture.nativeElement as HTMLElement;

    await router.navigateByUrl('/ui-explorer');
    fixture.detectChanges();
    flushUiConfig(http);
    expect(compiled.querySelector('.app-shell__tour-trigger')).toBeNull();
    http.expectOne('/api/ui-explorer/input-options').flush({ ...uiExplorerInputOptions(), systems: [] });
    http.expectOne('/api/analysis/ai/options').flush({ models: [] });
    await fixture.whenStable();

    compiled.querySelector<HTMLButtonElement>('.app-shell__tour-trigger')!.click();
    await fixture.whenStable();
    expect(document.querySelector('app-form-tour h2')?.textContent).toBe('Dodaj frontend do katalogu');
    expect(document.querySelector('app-form-tour .form-tour__progress')?.textContent?.trim()).toBe('Krok 1 z 1');
    http.verify();
  });

  it('should render the change verification shell on the change verification route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/change-verification');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const navLink = compiled.querySelector(
      'a.app-shell__nav-item[aria-label="Change Verification"]'
    );

    expect(compiled.querySelector('app-change-verification-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-link')?.textContent?.trim()).toBe(
      'CRM Workspace'
    );
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Change Verification'
    );
    expect(compiled.querySelector('.app-shell__title-block h1')?.textContent).toContain(
      'Change Verification'
    );
    expect(compiled.querySelector('.app-shell__info-trigger')).toBeNull();
    expect(navLink).not.toBeNull();
    expect(compiled.textContent).toContain('Verify a change before release');
  });

  it('should render the config drift viewer verification route', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/config-drift-viewer');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-config-drift-viewer-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Config Drift Viewer'
    );
    expect(compiled.textContent).toContain('Porównaj konfigurację środowisk');
    expect(compiled.querySelector('app-config-drift-viewer-page button')).not.toBeNull();
    expect(
      compiled.querySelector(
        'a.app-shell__nav-item[aria-label="Config Drift Viewer"]'
      )
    ).not.toBeNull();
    expect(
      compiled.querySelector(
        'a.app-shell__nav-item[aria-label="Config Drift Viewer"] .material-symbols-outlined'
      )?.textContent?.trim()
    ).toBe('build_circle');
  });

  it('should render the Config Drift Viewer Pipeline in Tool Workbench', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/config-drift-viewer-tools');
    fixture.detectChanges();
    flushUiConfig(http, 'CRM Workspace');
    http.expectOne('/api/config-drift-viewer/v1/input-options').flush({
      modes: ['BASIC', 'DEEP'],
      branches: ['dev1', 'test2'],
      repositories: [{ id: 'runtime-config', label: 'Config repository' }],
      systems: [{ id: 'backend', label: 'Backend', configurationDirectory: 'backend' }]
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-config-drift-viewer-workbench-page')).not.toBeNull();
    expect(compiled.querySelector('.app-shell__breadcrumb-current')?.textContent?.trim()).toBe(
      'Config Drift Viewer Pipeline'
    );
    expect(compiled.querySelector('.app-shell__info-tooltip')?.textContent).toContain(
      'POST /api/config-drift-viewer/v1/workbench/preview'
    );
    expect(
      compiled.querySelector('a.app-shell__nav-item[aria-label="Config Drift Viewer"]')
    ).not.toBeNull();
    expect(compiled.textContent).toContain('Source acquisition');
    expect(compiled.textContent).toContain('Wartości operatorskie i granica AI są rozdzielone');
    expect(compiled.textContent).toContain(
      'prompt i artefakty korzystają wyłącznie z modelu sanitizowanego'
    );
    expect(compiled.textContent).toContain('BASIC nie generuje inputu AI');
  });

  it('should remount an active analysis feature from the sidebar as a fresh run screen', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/flow-explorer');
    fixture.detectChanges();
    flushUiConfig(http);
    flushFlowExplorerStartup(http);
    await fixture.whenStable();
    fixture.detectChanges();

    const firstFlowExplorer = flowExplorerComponent(fixture);
    firstFlowExplorer.selectSystem(firstFlowExplorer.systems()[0]);
    fixture.detectChanges();
    http.expectOne('/api/gitlab/systems/crm-service/branches').flush({
      systemId: 'crm-service',
      branches: [{ name: 'main', isDefault: true }],
      truncated: false,
      warnings: []
    });
    http
      .expectOne(
        (request) =>
          request.url === '/api/flow-explorer/systems/crm-service/endpoints' &&
          request.params.get('branch') === 'main'
      )
      .flush(flowExplorerEndpointInventory());
    await fixture.whenStable();
    fixture.detectChanges();

    expect(firstFlowExplorer.selectedSystemId()).toBe('crm-service');
    expect(fixture.nativeElement.textContent).toContain('CRM Service');

    const flowExplorerNavLink = fixture.nativeElement.querySelector(
      'a.app-shell__nav-item[aria-label="Flow Explorer"]'
    ) as HTMLAnchorElement | null;

    flowExplorerNavLink?.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    flushFlowExplorerStartup(http);
    await fixture.whenStable();
    fixture.detectChanges();

    const freshFlowExplorer = flowExplorerComponent(fixture);
    expect(router.url).toBe('/flow-explorer');
    expect(freshFlowExplorer).not.toBe(firstFlowExplorer);
    expect(freshFlowExplorer.selectedSystemId()).toBe('');
    expect(fixture.nativeElement.textContent).toContain('Select application');
  });
});

function navigationGroups(fixture: ComponentFixture<AppShellComponent>) {
  const shell = fixture.nativeElement as HTMLElement;

  return {
    analysis: shell.querySelector<HTMLButtonElement>('[aria-controls="sidebar-group-analysis-features"]')!,
    analysisList: shell.querySelector<HTMLElement>('#sidebar-group-analysis-features')!,
    workbench: shell.querySelector<HTMLButtonElement>('[aria-controls="sidebar-group-tool-workbench"]')!
  };
}

function sidebarDropList(fixture: ComponentFixture<AppShellComponent>, group: string): CdkDropList {
  return fixture.debugElement.query(By.css(`#sidebar-group-${group}`)).injector.get(CdkDropList);
}

function sidebarLinks(fixture: ComponentFixture<AppShellComponent>, group: string): string[] {
  const shell = fixture.nativeElement as HTMLElement;
  return Array.from(shell.querySelectorAll(`#sidebar-group-${group} a[href]`), link => link.getAttribute('href')!);
}

function flushUiConfig(http: HttpTestingController, title = 'Team Delivery Workspace', releaseSummaryEnabled = false): void {
  http.expectOne('/api/ui/config').flush({
    releaseSummaryEnabled,
    title,
    subtitle: title === 'Team Delivery Workspace' ? null : 'Team Delivery Workspace',
    defaultTitle: 'Team Delivery Workspace',
    defaultBranch: 'main'
  });
}

function workspaceSettingsResponse(): Record<string, unknown> {
  return {
    workspaceEnabled: true,
    domainMethods: [],
    authentication: Object.fromEntries(['jira', 'confluence', 'gitLab', 'configDriftViewerGitLab', 'elasticsearch', 'dynatrace']
      .map(id => [id, {selection: 'AUTO', defaultMethod: null, activeMethod: null}])),
    settingsPath: '~/.tdw/settings',
    values: {
      appUi: {
        title: {
          propertyKey: 'app.ui.title',
          value: 'CRM Workspace',
          applicationValue: 'CRM Workspace',
          workspaceValue: null,
          source: 'APPLICATION_PROPERTIES',
          secret: false
        }
      },
      copilot: {
        localGithubToken: {
          propertyKey: 'workspace.copilot.fine-grained-pat',
          value: 'github_pat_crm_test_token',
          applicationValue: '',
          workspaceValue: 'github_pat_crm_test_token',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      },
      jira: {
        baseUrl: {
          propertyKey: 'analysis.jira.base-url',
          value: 'https://jira.example.com',
          applicationValue: 'https://jira.example.com',
          workspaceValue: null,
          source: 'APPLICATION_PROPERTIES',
          secret: false
        },
        token: {
          propertyKey: 'analysis.jira.tn',
          value: 'jira_secret',
          applicationValue: '',
          workspaceValue: 'jira_secret',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      },
      confluence: {
        baseUrl: {
          propertyKey: 'analysis.confluence.base-url',
          value: 'https://confluence.workspace.example.invalid',
          applicationValue: 'https://confluence.example.com',
          workspaceValue: 'https://confluence.workspace.example.invalid',
          source: 'WORKSPACE_SETTINGS',
          secret: false
        },
        token: {
          propertyKey: 'analysis.confluence.tn',
          value: 'confluence_secret',
          applicationValue: '',
          workspaceValue: 'confluence_secret',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      },
      gitLab: {
        baseUrl: {
          propertyKey: 'analysis.gitlab.base-url',
          value: 'https://gitlab.example.com',
          applicationValue: 'https://gitlab.example.com',
          workspaceValue: null,
          source: 'APPLICATION_PROPERTIES',
          secret: false
        },
        group: {
          propertyKey: 'analysis.gitlab.group',
          value: 'platform/backend',
          applicationValue: 'platform/app',
          workspaceValue: 'platform/backend',
          source: 'WORKSPACE_SETTINGS',
          secret: false
        },
        token: {
          propertyKey: 'analysis.gitlab.tn',
          value: 'glpat_secret',
          applicationValue: '',
          workspaceValue: 'glpat_secret',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      },
      configDriftViewerGitLab: {
        baseUrl: {
          propertyKey: 'integrations.gitlab.named.connections.runtime-config.base-url',
          value: 'https://runtime-config.workspace.example.invalid',
          applicationValue: 'https://runtime-config.crm.example.invalid',
          workspaceValue: 'https://runtime-config.workspace.example.invalid',
          source: 'WORKSPACE_SETTINGS',
          secret: false
        },
        token: {
          propertyKey: 'integrations.gitlab.named.connections.runtime-config.tn',
          value: 'glpat_runtime_config_secret',
          applicationValue: '',
          workspaceValue: 'glpat_runtime_config_secret',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      },
      elasticsearch: {
        baseUrl: {
          propertyKey: 'analysis.elasticsearch.base-url',
          value: 'https://elastic.workspace.example.invalid',
          applicationValue: 'https://elastic.example.com',
          workspaceValue: 'https://elastic.workspace.example.invalid',
          source: 'WORKSPACE_SETTINGS',
          secret: false
        },
        kibanaSpaceId: {
          propertyKey: 'analysis.elasticsearch.kibana-space-id',
          value: 'default',
          applicationValue: 'default',
          workspaceValue: null,
          source: 'APPLICATION_PROPERTIES',
          secret: false
        },
        indexPattern: {
          propertyKey: 'analysis.elasticsearch.index-pattern',
          value: 'logs-platform-*',
          applicationValue: 'logs-*',
          workspaceValue: 'logs-platform-*',
          source: 'WORKSPACE_SETTINGS',
          secret: false
        },
        authorizationHeader: {
          propertyKey: 'analysis.elasticsearch.authorization-header',
          value: 'Bearer elastic-secret',
          applicationValue: '',
          workspaceValue: 'Bearer elastic-secret',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      },
      dynatrace: {
        baseUrl: {
          propertyKey: 'analysis.dynatrace.base-url',
          value: 'https://dynatrace.workspace.example.invalid',
          applicationValue: 'https://dynatrace.example.com',
          workspaceValue: 'https://dynatrace.workspace.example.invalid',
          source: 'WORKSPACE_SETTINGS',
          secret: false
        },
        apiToken: {
          propertyKey: 'analysis.dynatrace.api-tn',
          value: 'dt0c01_secret',
          applicationValue: '',
          workspaceValue: 'dt0c01_secret',
          source: 'WORKSPACE_SETTINGS',
          secret: true
        }
      }
    }
  };
}

function uiExplorerInputOptions() {
  return {
    featureId: 'ui-explorer',
    executionAvailability: {
      status: 'AVAILABLE',
      code: 'READY',
      message: 'CRM UI documentation is available.',
      missingCapabilities: []
    },
    systems: [
      { systemId: 'crm-agent-portal', label: 'CRM Agent Portal', summary: 'Syntetyczny frontend CRM.' }
    ],
    defaultSectionModes: [{ sectionId: 'OVERVIEW', mode: 'DEEP' }],
    sections: [
      { sectionId: 'OVERVIEW', label: 'Cel widoku', description: 'Cel ekranu CRM.' }
    ],
    modes: [
      { mode: 'OFF', label: 'Pomiń', description: 'Pomiń sekcję.' },
      { mode: 'COMPACT', label: 'Skrót', description: 'Skrócony opis.' },
      { mode: 'DEEP', label: 'Pogłęb', description: 'Pogłębiony opis.' }
    ],
    configurationFindings: []
  };
}

function uiExplorerScreenCatalog() {
  return {
    systemId: 'crm-agent-portal',
    systemLabel: 'CRM Agent Portal',
    sourceRevision: { branch: 'main', revision: 'crm-revision-a1b2c3' },
    status: 'READY',
    screens: [
      {
        screenId: 'crm-contact-create',
        label: 'Utworzenie kontaktu CRM',
        routePattern: '/contacts/new',
        parentRoutePattern: '/contacts',
        status: 'READY',
        lazyLoaded: true,
        guards: ['crm-role-guard'],
        routeParameters: [],
        limitations: []
      }
    ],
    diagnostics: [],
    limitations: [],
    boundary: {
      visitedRouteNodeCount: 3,
      visitedRouteFileCount: 3,
      sourceReadCount: 12,
      aliasResolutionCount: 4,
      unresolvedEdgeCount: 0,
      limitReached: false,
      maxRouteNodes: 400,
      maxRouteFiles: 80,
      maxSourceReads: 300,
      maxAliasResolutions: 500,
      maxImportDepth: 12
    }
  };
}

type FlowExplorerComponentDriver = {
  systems: () => FlowExplorerSystemOption[];
  selectedSystemId: () => string;
  selectSystem(system: FlowExplorerSystemOption): void;
};

function flowExplorerComponent(fixture: ComponentFixture<App>): FlowExplorerComponentDriver {
  const debugElement = fixture.debugElement.query(By.directive(FlowExplorerPageComponent));
  expect(debugElement).not.toBeNull();
  return debugElement.componentInstance as unknown as FlowExplorerComponentDriver;
}

function flushFlowExplorerStartup(http: HttpTestingController): void {
  http.expectOne('/api/flow-explorer/systems').flush([flowExplorerSystem('crm-service')]);
  http.expectOne('/api/analysis/ai/options').flush({
    defaultModel: 'gpt-5.4',
    defaultReasoningEffort: 'medium',
    defaultReasoningEfforts: ['low', 'medium', 'high'],
    models: []
  });
}

function flowExplorerSystem(systemId: string): FlowExplorerSystemOption {
  return {
    systemId,
    name: 'CRM Service',
    shortName: 'CRM',
    kind: 'internal-application',
    lifecycleStatus: 'active',
    operationalStatus: 'healthy',
    criticality: 'high',
    summary: 'Customer relationship core API.',
    aliases: ['crm'],
    repositoryCount: 2,
    codeSearchScopeCount: 1,
    ownerTeamIds: ['team-crm']
  };
}

function flowExplorerEndpointInventory(): FlowExplorerEndpointInventoryResponse {
  return {
    systemId: 'crm-service',
    requestedBranch: 'main',
    resolvedRef: 'main',
    gitLabGroup: 'platform/backend',
    endpointPathPrefix: '',
    httpMethod: '',
    repositoryCount: 1,
    scannedRepositoryCount: 1,
    endpointCount: 1,
    candidateFileCount: 1,
    scannedFileCount: 1,
    scannedFileLimitReached: false,
    dataCollectedAt: '2026-06-18T10:00:00Z',
    repositories: [],
    endpoints: [
      {
        endpointId: 'crm-api:GET /api/customers/{id}',
        method: 'GET',
        methods: ['GET'],
        path: '/api/customers/{id}',
        pathExpression: '/api/customers/{id}',
        summary: 'Customer lookup',
        description: 'Returns customer details.',
        operationId: 'getCustomer',
        tags: ['customers'],
        controllerClass: 'CustomerController',
        handlerMethod: 'getCustomer',
        source: null,
        parameters: [],
        confidence: 'high',
        limitations: [],
        suggestedNextReads: [],
        tooltipDetails: null
      }
    ],
    limitations: []
  };
}
