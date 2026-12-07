import {Component, input, output, inject, signal, computed, effect} from '@angular/core';
import {SystemAssistantApi} from './system-assistant-api.service';
import {DatePipe} from '@angular/common';
import {CdkDrag} from '@angular/cdk/drag-drop';
import {MatTooltipModule} from '@angular/material/tooltip';
import {TextFieldComponent} from '../../components/text-field/text-field';
import {ChoiceSelectComponent} from '../../components/choice-select/choice-select';
import {FormFieldComponent} from '../../components/form-field/form-field';
import {AssistantApiDefinition, AssistantProfile, AssistantAuthProfile, AssistantAuthType, AssistantOidcConnection} from './system-assistant.models';
import {AUTH_TYPES, authErrors, newAuthProfile} from './assistant-auth';
import {AssistantOrderHandle} from './assistant-order-handle';

@Component({
  selector: 'app-assistant-auth-profiles',
  imports: [AssistantOrderHandle, CdkDrag, TextFieldComponent, ChoiceSelectComponent, FormFieldComponent, DatePipe, MatTooltipModule],
  templateUrl: './assistant-auth-profiles.html',
  styleUrl: './assistant-auth-profiles.scss'
})
export class AssistantAuthProfiles {
  readonly profiles = input.required<AssistantAuthProfile[]>();
  readonly assistantProfiles = input<AssistantProfile[]>([]);
  readonly apis = input.required<AssistantApiDefinition[]>();
  readonly disabled = input(false);
  readonly dirty = input(false);
  readonly showErrors = input(false);
  readonly busyId = input('');
  readonly connections = input<Record<string, AssistantOidcConnection>>({});
  readonly expandedIds = input<ReadonlySet<string>>(new Set());
  readonly expansionToggled = output<string>();
  readonly profilesChange = output<AssistantAuthProfile[]>();
  readonly orderChanged = output<{from: number; to: number}>();
  readonly login = output<string>();
  readonly disconnect = output<string>();
  readonly testScript = output<string>();
  private readonly api = inject(SystemAssistantApi);
  readonly files = signal<{value: string; label: string}[]>([]);
  readonly filesLoaded = signal(false);
  readonly fileError = signal('');
  private readonly scriptVisible = computed(() => this.profiles().some(p => p.type === 'SCRIPT' && this.expandedIds().has(p.id)));
  private readonly loadFiles = effect(() => { if (this.scriptVisible()) this.refreshFiles(); });
  refreshFiles(): void {
    this.api.scriptFiles().subscribe({
      next: names => { this.filesLoaded.set(true); this.files.set(names.map(value => ({value, label: this.methodName(value)}))); this.fileError.set(''); },
      error: () => { this.files.set([]); this.fileError.set('Nie udało się pobrać listy metod domenowych.'); }
    });
  }
  private methodName(file: string): string { return file.replace(/\.ps1$/i, ''); }

  methodOptions(selected: string | null) {
    const options = this.files();
    if (selected && !options.some(option => option.value === selected))
      return [{value: selected, label: this.methodName(selected), disabled: true}, ...options];
    return options;
  }

  scriptError(profile: AssistantAuthProfile): string {
    if (this.fileError()) return this.fileError();
    if (this.filesLoaded() && profile.scriptFileName && !this.files().some(item => item.value === profile.scriptFileName))
      return 'Niedostępna metoda domenowa: ' + this.methodName(profile.scriptFileName);
    return this.error(profile, 'scriptFileName');
  }
  readonly types = AUTH_TYPES;
  readonly methods = [{value: 'client_secret_basic', label: 'Basic — nagłówek'}, {value: 'client_secret_post', label: 'Parametry formularza'}];
  readonly oidcMethods = [{value: 'none', label: 'Bez sekretu — klient publiczny'}, ...this.methods];
  typeLabel(type: AssistantAuthType): string { return this.types.find(item => item.value === type)?.label || type; }

  update(index: number, key: keyof AssistantAuthProfile, value: string): void {
    if (this.disabled()) return;
    this.profilesChange.emit(this.profiles().map((profile, i) => {
      if (i !== index) return profile;
      if (key === 'type') return newAuthProfile(value as AssistantAuthType, profile.id, profile.name, window.location.origin);
      const next = {...profile, [key]: value};
      if (key === 'clientSecret' && profile.type === 'OIDC') next.clientAuthentication = !value.trim() ? 'none'
        : profile.clientAuthentication === 'none' ? 'client_secret_basic' : profile.clientAuthentication;
      return next;
    }));
  }
  usages(id: string): string { return this.assistantProfiles().flatMap(profile => profile.apiBindings.filter(binding => binding.authProfileId === id)
    .map(binding => `${profile.name} / ${this.apis().find(api => api.id === binding.apiId)?.name || binding.apiId}`)).join(', '); }
  remove(index: number): void {
    if (!this.disabled() && !this.usages(this.profiles()[index].id)) this.profilesChange.emit(this.profiles().filter((_, i) => i !== index));
  }
  error(profile: AssistantAuthProfile, key: string): string { return this.showErrors() ? authErrors(profile)[key] || '' : ''; }
}
