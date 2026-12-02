import { Component, OnInit, computed, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { DecimalPipe } from '@angular/common';
import { environment } from '../../../environments/environment';
import { DashboardResponse } from '../../core/models';

type ChartTab = 'daily' | 'weekly' | 'monthly';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [MatIconModule, DecimalPipe, RouterLink],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss',
})
export class DashboardComponent implements OnInit {
  readonly loading = signal(true);
  readonly data = signal<DashboardResponse | null>(null);
  readonly error = signal<string | null>(null);
  readonly chartTab = signal<ChartTab>('daily');
  readonly chartHover = signal<number | null>(null);
  readonly comparacaoHover = signal<number | null>(null);

  readonly today = new Date().toLocaleDateString('pt-BR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  readonly chartSeries = computed(() => {
    const d = this.data();
    if (!d) return [];
    switch (this.chartTab()) {
      case 'daily':
        return d.graficoDiario ?? [];
      case 'weekly':
        return d.graficoSemanal ?? [];
      default:
        return d.graficoMensal ?? [];
    }
  });

  readonly chartMax = computed(() => Math.max(...this.chartSeries().map((s) => s.vendas), 1));

  readonly chartTotal = computed(() =>
    this.chartSeries().reduce((acc, s) => acc + (Number(s.vendas) || 0), 0),
  );

  readonly variacaoHoje = computed(() => {
    const d = this.data();
    if (!d || !d.vendasOntem || d.vendasOntem <= 0) return null;
    const p = ((d.vendasHoje - d.vendasOntem) / d.vendasOntem) * 100;
    return {
      up: p >= 0,
      label: (p >= 0 ? '+' : '') + p.toFixed(0) + '% vs ontem',
    };
  });

  readonly comparacao = computed(() => this.data()?.comparacaoSemanaPassada ?? null);

  readonly comparacaoDelta = computed(() => {
    const c = this.comparacao();
    if (!c) return null;
    const hoje = Number(c.vendasHojeAteAgora) || 0;
    const ant = Number(c.vendasSemanaPassadaAteAgora) || 0;
    const diff = hoje - ant;
    if (ant <= 0 && hoje <= 0) return null;
    if (ant <= 0) {
      return { up: true, label: 'novo', diff, pctLabel: 'sem venda na semana passada' };
    }
    const pct = (diff / ant) * 100;
    return {
      up: diff >= 0,
      label: (pct >= 0 ? '+' : '') + pct.toFixed(0) + '%',
      diff,
      pctLabel: (pct >= 0 ? '+' : '') + pct.toFixed(0) + '% vs mesmo horário',
    };
  });

  readonly comparacaoMax = computed(() => {
    const pts = this.comparacao()?.porHora ?? [];
    let max = 1;
    for (const p of pts) {
      max = Math.max(max, Number(p.hojeAcumulado) || 0, Number(p.semanaPassadaAcumulado) || 0);
    }
    return max;
  });

  constructor(private readonly http: HttpClient) {}

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.loading.set(true);
    this.error.set(null);
    this.http.get<DashboardResponse>(`${environment.apiUrl}/api/dashboard`).subscribe({
      next: (d) => {
        this.data.set(d);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.data.set(null);
        this.loading.set(false);
        this.error.set(this.messageForError(err));
      },
    });
  }

  setChartTab(t: ChartTab): void {
    this.chartTab.set(t);
    this.chartHover.set(null);
  }

  chartTabLabel(): string {
    switch (this.chartTab()) {
      case 'daily':
        return 'Últimos 7 dias';
      case 'weekly':
        return 'Últimas 8 semanas';
      default:
        return 'Últimos meses';
    }
  }

  barHeight(vendas: number): number {
    if (!vendas) return 4;
    return Math.max(10, Math.round((vendas / this.chartMax()) * 100));
  }

  comparacaoBarHeight(valor: number): number {
    if (!valor) return 3;
    return Math.max(6, Math.round((valor / this.comparacaoMax()) * 100));
  }

  capitalizar(s: string): string {
    if (!s) return '';
    return s.charAt(0).toUpperCase() + s.slice(1);
  }

  isPeak(vendas: number): boolean {
    return vendas > 0 && vendas >= this.chartMax() * 0.995;
  }

  shouldShowValue(vendas: number, index: number): boolean {
    if (!vendas) return false;
    if (this.chartHover() === index) return true;
    if (this.chartHover() !== null) return false;
    return this.isPeak(vendas) || vendas / this.chartMax() >= 0.55;
  }

  formatShortMoney(v: number): string {
    if (v >= 1000) {
      return (v / 1000).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + 'k';
    }
    return v.toLocaleString('pt-BR', { maximumFractionDigits: 0 });
  }

  shortLabel(rotulo: string): string {
    if (this.chartTab() !== 'daily') {
      return rotulo;
    }
    const r = (rotulo || '').toLowerCase().trim();
    const map: Record<string, string> = {
      domingo: 'dom',
      'segunda-feira': 'seg',
      'terça-feira': 'ter',
      'terca-feira': 'ter',
      'quarta-feira': 'qua',
      'quinta-feira': 'qui',
      'sexta-feira': 'sex',
      sábado: 'sáb',
      sabado: 'sáb',
      sunday: 'dom',
      monday: 'seg',
      tuesday: 'ter',
      wednesday: 'qua',
      thursday: 'qui',
      friday: 'sex',
      saturday: 'sáb',
    };
    if (map[r]) return map[r];
    if (r.length <= 6) return rotulo;
    return rotulo.slice(0, 3);
  }

  private messageForError(err: HttpErrorResponse): string {
    if (err.status === 0) {
      return `Sem resposta de ${environment.apiUrl}. Verifique se o backend está no ar.`;
    }
    if (err.status === 401) return 'Sessão expirada. Faça login novamente.';
    if (err.status === 403) return 'Acesso negado a este recurso.';
    if (err.status >= 500) return 'Erro no servidor ao montar o painel.';
    const body = err.error as { detail?: string; message?: string } | null;
    return body?.detail ?? body?.message ?? `Falha ao carregar (HTTP ${err.status}).`;
  }
}
