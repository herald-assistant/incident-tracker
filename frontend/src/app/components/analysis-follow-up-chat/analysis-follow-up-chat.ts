import { NgTemplateOutlet } from '@angular/common';
import { TextFieldComponent } from '../text-field/text-field';
import { Component, DestroyRef, ElementRef, afterRenderEffect, computed, inject, input, output, signal, viewChild } from '@angular/core';

import {
  AnalysisAiToolFeedback,
  AnalysisAiActivityEvent,
  AnalysisChatMessageResponse,
  AnalysisEvidenceItem,
  AnalysisEvidenceSection
} from '../../core/models/analysis.models';
import {
  formatEvidenceSectionTitle
} from '../../core/utils/analysis-display.utils';
import { copyElementToClipboard } from '../../core/utils/clipboard.utils';
import { AttributeNamePipe } from '../../core/pipes/attribute-name.pipe';
import { MarkdownContentComponent } from '../markdown-content/markdown-content';
import { textDiff } from '../../core/utils/text-diff.utils';
import type { TextDiffLine } from '../../core/utils/text-diff.utils';

interface ReportChangeGroup {
  title: string;
  parts: { title: string | null; lines: TextDiffLine[] }[];
}

interface ChatActivityRow {
  id: string;
  label: string;
  completed: boolean;
}

const TOOL_ACTIVITY_LABELS = new Map([
  ['gitlab_search_repository_candidates', 'Wyszukiwanie kodu źródłowego'],
  ['gitlab_read_repository_file', 'Odczyt kodu źródłowego'],
  ['gitlab_read_repository_file_chunk', 'Odczyt kodu źródłowego']
]);

function buildChatActivity(events: AnalysisAiActivityEvent[]): ChatActivityRow[] {
  const rows: ChatActivityRow[] = [];
  const tools = new Map<string, ChatActivityRow>();
  const completedToolIds = new Set<string>();
  let runningTools = 0;
  const startAnalysis = (): ChatActivityRow => {
    const row = { id: `analysis:${rows.length}`, label: 'Trwa analiza AI', completed: false };
    rows.push(row);
    return row;
  };
  let analysis: ChatActivityRow | undefined = startAnalysis();
  const completeAnalysis = () => {
    if (analysis) {
      analysis.completed = true;
      analysis = undefined;
    }
  };

  for (const event of events) {
    if (event.type === 'assistant.turn_end') {
      completeAnalysis();
      continue;
    }
    if (event.type === 'assistant.turn_start') {
      if (!analysis && runningTools === 0) analysis = startAnalysis();
      continue;
    }

    const id = event.toolCallId;
    if (!id) continue;

    if (event.type === 'tool.execution_complete') {
      completedToolIds.add(id);
      const tool = tools.get(id);
      if (tool && !tool.completed) {
        tool.completed = true;
        if (--runningTools === 0) analysis = startAnalysis();
      }
      continue;
    }

    if (event.type !== 'tool.execution_start' || tools.has(id)) continue;
    const configured = event.details?.['activityLabel'];
    const label = (typeof configured === 'string' ? configured.trim() : '') || TOOL_ACTIVITY_LABELS.get(event.toolName);
    if (!label) continue;

    completeAnalysis();
    const tool = { id: `tool:${id}`, label, completed: completedToolIds.has(id) };
    tools.set(id, tool);
    rows.push(tool);
    if (!tool.completed) {
      runningTools++;
    } else if (runningTools === 0) {
      analysis = startAnalysis();
    }
  }
  return rows;
}

@Component({
  selector: 'app-analysis-follow-up-chat',
  imports: [NgTemplateOutlet, TextFieldComponent, MarkdownContentComponent, AttributeNamePipe],
  templateUrl: './analysis-follow-up-chat.html',
  styleUrl: './analysis-follow-up-chat.scss',
  host: { '[class.is-compact]': 'compact()' }
})
export class AnalysisFollowUpChatComponent {
  private readonly destroyRef = inject(DestroyRef);

  readonly messages = input<AnalysisChatMessageResponse[]>([]);
  readonly messageAttachmentNames = input<Record<string, readonly string[]>>({});
  readonly pendingAttachmentNames = input<readonly string[]>([]);
  readonly uploadingAttachments = input(false);
  readonly error = input('');
  readonly canUseChat = input(false);
  readonly unavailableMessage = input('Chat jest dostępny dopiero dla zakończonej analizy uruchomionej w backendzie.');
  readonly isSubmitting = input(false);
  readonly needsAuth = input(false);
  readonly authActionLabel = input('Workspace Settings');
  readonly openByDefault = input(false);
  readonly staticPanel = input(false);
  readonly compact = input(false);
  readonly eyebrow = input('Follow-up');
  readonly title = input('Kontynuacja analizy');
  readonly emptyText = input('Po zakończeniu analizy możesz dopytać AI o wynik albo zlecić dodatkową weryfikację.');
  readonly inputLabel = input('Wiadomość do AI');
  readonly placeholder = input('np. Poproś o doprecyzowanie wyniku albo dodatkową weryfikację.');
  readonly submitLabel = input('Wyślij');
  readonly submittingLabel = input('Wysyłanie');
  readonly ariaLabel = input('Follow-up chat');

  readonly sendMessage = output<string>();
  readonly clearError = output<void>();
  readonly connectAuth = output<void>();

  readonly messageText = signal('');
  readonly localError = signal('');
  readonly copiedChatMessageId = signal<string | null>(null);
  protected readonly reportChangeView = signal<ReportChangeGroup[] | null>(null);
  private readonly reportChangeDialog = viewChild<ElementRef<HTMLDialogElement>>('reportChangeDialog');
  private readonly messageList = viewChild<ElementRef<HTMLElement>>('messageList');
  private readonly followLatest = signal(true);

  readonly hasActiveAssistantMessage = computed(() =>
    this.messages().some((message) => message.role === 'ASSISTANT' && message.status === 'IN_PROGRESS')
  );
  protected readonly activityRows = computed(() => {
    const message = this.messages().find(item => item.role === 'ASSISTANT' && item.status === 'IN_PROGRESS');
    return message ? buildChatActivity(message.aiActivityEvents ?? []) : [];
  });
  readonly displayedError = computed(() => this.localError() || this.error());
  readonly canSubmit = computed(
    () =>
      this.canUseChat() &&
      !this.isSubmitting() &&
      !this.hasActiveAssistantMessage() &&
      this.messageText().trim().length > 0
  );
  private copyFeedbackHandle: number | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => this.clearCopyFeedback());
    afterRenderEffect(() => {
      this.messages();
      const list = this.messageList()?.nativeElement;
      if (this.compact() && this.followLatest() && list) list.scrollTop = list.scrollHeight;
    });
  }

  protected trackScroll(): void {
    const list = this.messageList()?.nativeElement;
    if (list) this.followLatest.set(list.scrollHeight - list.scrollTop - list.clientHeight < 48);
  }

  protected onMessageKeydown(event: KeyboardEvent): void {
    if (!this.compact() || event.key !== 'Enter' || event.shiftKey || event.ctrlKey || event.metaKey || event.altKey || event.isComposing) return;
    event.preventDefault();
    if (this.canSubmit()) this.submit(event);
  }

  protected onMessageChanged(value: string): void {
    this.messageText.set(value);
    this.localError.set('');
    if (this.error()) {
      this.clearError.emit();
    }
  }

  protected preventStaticPanelToggle(event: Event): void {
    if (this.staticPanel()) {
      event.preventDefault();
    }
  }

  protected submit(event: Event): void {
    event.preventDefault();

    const message = this.messageText().trim();
    if (!message) {
      this.localError.set('Wpisz pytanie albo polecenie do AI.');
      return;
    }
    if (!this.canUseChat()) {
      this.localError.set(this.unavailableMessage());
      return;
    }
    if (this.hasActiveAssistantMessage()) {
      this.localError.set('Poczekaj na zakończenie poprzedniej odpowiedzi AI.');
      return;
    }

    this.localError.set('');
    this.followLatest.set(true);
    this.sendMessage.emit(message);
    this.messageText.set('');
  }

  protected chatMessageTitle(message: AnalysisChatMessageResponse): string {
    if (message.role === 'USER') {
      return 'Operator';
    }
    if (message.status === 'IN_PROGRESS') {
      return 'AI odpowiada';
    }
    if (message.status === 'FAILED') {
      return 'AI zakończyło odpowiedź błędem';
    }
    return 'AI';
  }

  protected canCopyChatMessage(message: AnalysisChatMessageResponse): boolean {
    return message.status !== 'IN_PROGRESS';
  }

  protected evidenceSectionTitle(section: AnalysisEvidenceSection): string {
    return formatEvidenceSectionTitle(section);
  }

  protected isReportChangeSection(section: AnalysisEvidenceSection): boolean {
    return section.provider === 'report' && section.category === 'report-change';
  }

  protected reportChangeItems(message: AnalysisChatMessageResponse): AnalysisEvidenceItem[] {
    return message.toolEvidenceSections
      .filter((section) => this.isReportChangeSection(section))
      .flatMap((section) => section.items)
      .filter((item) => item.attributes.some((attribute) => attribute.name === 'before')
        && item.attributes.some((attribute) => attribute.name === 'after'));
  }

  protected openReportChanges(message: AnalysisChatMessageResponse): void {
    const groups = new Map<string, ReportChangeGroup>();
    for (const item of this.reportChangeItems(message)) {
      const delimiter = item.title.indexOf(' — ');
      const title = delimiter >= 0 ? item.title.slice(0, delimiter) : item.title;
      const partTitle = delimiter >= 0 ? item.title.slice(delimiter + 3) : null;
      const before = item.attributes.find((attribute) => attribute.name === 'before')!.value;
      const after = item.attributes.find((attribute) => attribute.name === 'after')!.value;
      if (!groups.has(title)) {
        groups.set(title, { title, parts: [] });
      }
      groups.get(title)!.parts.push({ title: partTitle, lines: textDiff(before, after) });
    }
    if (groups.size === 0) {
      return;
    }
    this.reportChangeView.set([...groups.values()]);
    this.reportChangeDialog()?.nativeElement.showModal();
  }

  protected closeReportChange(): void {
    this.reportChangeDialog()?.nativeElement.close();
    this.reportChangeView.set(null);
  }

  protected toolFeedbackTarget(feedback: AnalysisAiToolFeedback): string {
    return feedback.targetToolCallId
      ? `${feedback.targetToolName || 'tool'} (${feedback.targetToolCallId})`
      : feedback.targetToolName || 'tool';
  }

  protected toolFeedbackMeta(feedback: AnalysisAiToolFeedback): string {
    return [
      toolFeedbackUsefulnessLabel(feedback.usefulness),
      toolFeedbackIssueLabel(feedback.issueCategory),
      toolFeedbackImprovementLabel(feedback.improvementArea),
      feedback.confidence ? `pewność: ${feedback.confidence}` : ''
    ]
      .filter(Boolean)
      .join(' · ');
  }

  protected async copyChatMessage(
    messageElement: HTMLElement,
    message: AnalysisChatMessageResponse
  ): Promise<void> {
    const copied = await copyElementToClipboard(messageElement);
    if (!copied) {
      this.localError.set('Nie udało się skopiować wiadomości do schowka.');
      return;
    }

    this.localError.set('');
    this.copiedChatMessageId.set(message.id);
    this.clearCopyFeedback();
    this.copyFeedbackHandle = window.setTimeout(() => {
      if (this.copiedChatMessageId() === message.id) {
        this.copiedChatMessageId.set(null);
      }
      this.copyFeedbackHandle = null;
    }, 1600);
  }

  private clearCopyFeedback(): void {
    if (this.copyFeedbackHandle !== null) {
      window.clearTimeout(this.copyFeedbackHandle);
      this.copyFeedbackHandle = null;
    }
  }
}

function toolFeedbackUsefulnessLabel(value: string): string {
  if (!value) {
    return '';
  }
  const normalized = value.toLowerCase();
  if (normalized === 'useful') {
    return 'użyteczne';
  }
  if (normalized === 'partially_useful') {
    return 'częściowo użyteczne';
  }
  if (normalized === 'not_useful') {
    return 'nieużyteczne';
  }
  return value;
}

function toolFeedbackIssueLabel(value: string): string {
  if (!value || value.toLowerCase() === 'none') {
    return '';
  }
  return `problem: ${value}`;
}

function toolFeedbackImprovementLabel(value: string): string {
  if (!value || value.toLowerCase() === 'none') {
    return '';
  }
  return `poprawa: ${value}`;
}
