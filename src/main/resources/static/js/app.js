/* Business Intelligence Dashboard: frontend (vanilla JS + Chart.js) */
(() => {
  'use strict';

  const SECTIONS = {
    overview:  { title: 'Overview',          sub: 'Headline numbers for the selected period' },
    sales:     { title: 'Sales analysis',    sub: 'Monthly and yearly revenue trends' },
    products:  { title: 'Product analysis',  sub: 'Best and least sold products' },
    customers: { title: 'Customer analysis', sub: 'How customers buy' },
    regions:   { title: 'Regional analysis', sub: 'Sales performance by location' },
    reports:   { title: 'Reports',           sub: 'Filter, search and export sales records' },
  };

  const $ = (id) => document.getElementById(id);
  const form = $('filters');
  const charts = {};
  const state = { section: 'overview', metric: 'revenue', page: 0, size: 15, sort: 'date', dir: 'desc', search: '' };

  // ---------- formatting ----------
  const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 });
  const money2 = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });
  const int = new Intl.NumberFormat('en-US');
  const compact = new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 });
  const fmtMoney = (v) => money.format(Number(v) || 0);
  const fmtInt = (v) => int.format(Number(v) || 0);

  const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) =>
    ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  const monthLabel = (p) => {
    const [y, m] = p.split('-');
    return new Date(Number(y), Number(m) - 1, 1).toLocaleString('en-US', { month: 'short', year: '2-digit' });
  };

  // ---------- theme (read from CSS variables so charts follow light/dark) ----------
  const css = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  const PALETTE = ['#2f6fed', '#14b8a6', '#f59e0b', '#8b5cf6', '#ef4444', '#64748b'];

  function applyChartDefaults() {
    Chart.defaults.color = css('--muted');
    Chart.defaults.borderColor = css('--grid');
    Chart.defaults.font.family = getComputedStyle(document.body).fontFamily;
    Chart.defaults.maintainAspectRatio = false;
    Chart.defaults.plugins.legend.labels.usePointStyle = true;
  }

  // ---------- API ----------
  function queryString(extra = {}) {
    const p = new URLSearchParams();
    new FormData(form).forEach((v, k) => { if (v) p.set(k, v); });
    Object.entries(extra).forEach(([k, v]) => { if (v !== '' && v != null) p.set(k, v); });
    return p.toString();
  }

  async function api(path, extra) {
    const res = await fetch(`/api/${path}?${queryString(extra)}`);
    if (!res.ok) throw new Error(`${path}: HTTP ${res.status}`);
    return res.json();
  }

  // ---------- chart helpers ----------
  function draw(id, config) {
    if (charts[id]) charts[id].destroy();
    charts[id] = new Chart($(id), config);
  }

  const moneyAxis = { ticks: { callback: (v) => '$' + compact.format(v) } };
  const moneyTip = { callbacks: { label: (c) => ` ${c.dataset.label}: ${money2.format(c.parsed.y ?? c.parsed.x ?? c.parsed)}` } };

  function lineChart(id, labels, label, data, color = PALETTE[0]) {
    draw(id, {
      type: 'line',
      data: { labels, datasets: [{ label, data, borderColor: color, backgroundColor: color + '22', fill: true, tension: .3, pointRadius: 2, borderWidth: 2 }] },
      options: { interaction: { mode: 'index', intersect: false }, plugins: { legend: { display: false }, tooltip: moneyTip }, scales: { y: { beginAtZero: true, ...moneyAxis }, x: { grid: { display: false } } } },
    });
  }

  function barChart(id, labels, label, data, { horizontal = false, color = PALETTE[0], money: isMoney = true } = {}) {
    const axis = isMoney ? moneyAxis : {};
    draw(id, {
      type: 'bar',
      data: { labels, datasets: [{ label, data, backgroundColor: color, borderRadius: 4, maxBarThickness: 36 }] },
      options: {
        indexAxis: horizontal ? 'y' : 'x',
        plugins: {
          legend: { display: false },
          tooltip: { callbacks: { label: (c) => ` ${label}: ${isMoney ? money2.format(c.parsed[horizontal ? 'x' : 'y']) : fmtInt(c.parsed[horizontal ? 'x' : 'y'])}` } },
        },
        scales: horizontal
          ? { x: { beginAtZero: true, ...axis }, y: { grid: { display: false } } }
          : { y: { beginAtZero: true, ...axis }, x: { grid: { display: false } } },
      },
    });
  }

  function doughnut(id, labels, data) {
    draw(id, {
      type: 'doughnut',
      data: { labels, datasets: [{ data, backgroundColor: labels.map((_, i) => PALETTE[i % PALETTE.length]), borderColor: css('--surface'), borderWidth: 2 }] },
      options: {
        cutout: '62%',
        plugins: { legend: { position: 'bottom' }, tooltip: { callbacks: { label: (c) => ` ${c.label}: ${money2.format(c.parsed)}` } } },
      },
    });
  }

  // ---------- tables ----------
  function table(target, columns, rows) {
    if (!rows.length) { $(target).innerHTML = '<div class="empty">No data for the selected filters.</div>'; return; }
    const head = columns.map((c) => `<th class="${c.num ? 'num' : ''}">${esc(c.label)}</th>`).join('');
    const body = rows.map((r) => '<tr>' + columns.map((c) =>
      `<td class="${c.num ? 'num' : ''}">${esc(c.fmt ? c.fmt(r[c.key]) : r[c.key])}</td>`).join('') + '</tr>').join('');
    $(target).innerHTML = `<table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table>`;
  }

  // ---------- sections ----------
  const loaders = {
    async overview() {
      const [o, monthly, cats] = await Promise.all([api('overview'), api('sales/monthly'), api('sales/categories')]);
      $('kpi-revenue').textContent = fmtMoney(o.revenue);
      $('kpi-orders').textContent = fmtInt(o.orders);
      $('kpi-customers').textContent = fmtInt(o.customers);
      $('kpi-products').textContent = fmtInt(o.products);
      $('kpi-units').textContent = fmtInt(o.units);
      $('kpi-aov').textContent = money2.format(Number(o.avg_order_value) || 0);
      lineChart('chart-overview-trend', monthly.map((m) => monthLabel(m.period)), 'Revenue', monthly.map((m) => m.revenue));
      doughnut('chart-overview-categories', cats.map((c) => c.category), cats.map((c) => c.revenue));
    },

    async sales() {
      const [monthly, yearly] = await Promise.all([api('sales/monthly'), api('sales/yearly')]);
      const labels = monthly.map((m) => monthLabel(m.period));
      lineChart('chart-sales-monthly', labels, 'Revenue', monthly.map((m) => m.revenue));
      barChart('chart-sales-yearly', yearly.map((y) => y.period), 'Revenue', yearly.map((y) => y.revenue), { color: PALETTE[1] });
      barChart('chart-sales-orders', labels, 'Orders', monthly.map((m) => m.orders), { color: PALETTE[3], money: false });

      const total = monthly.reduce((s, m) => s + Number(m.revenue), 0);
      const best = monthly.reduce((a, m) => (!a || Number(m.revenue) > Number(a.revenue) ? m : a), null);
      const worst = monthly.reduce((a, m) => (!a || Number(m.revenue) < Number(a.revenue) ? m : a), null);
      const last = monthly[monthly.length - 1];
      const prev = monthly[monthly.length - 2];
      const change = last && prev && Number(prev.revenue) > 0 ? (Number(last.revenue) / Number(prev.revenue) - 1) * 100 : null;
      const kpi = (label, value, note = '') =>
        `<div class="kpi"><span class="kpi-label">${esc(label)}</span><strong class="kpi-value">${esc(value)}</strong><span class="kpi-note">${esc(note)}</span></div>`;
      $('sales-stats').innerHTML = monthly.length
        ? kpi('Average per month', fmtMoney(total / monthly.length), `${monthly.length} months`)
          + kpi('Best month', monthLabel(best.period), fmtMoney(best.revenue))
          + kpi('Weakest month', monthLabel(worst.period), fmtMoney(worst.revenue))
          + kpi('Latest month vs previous', change == null ? 'n/a' : `${change >= 0 ? '+' : ''}${change.toFixed(1)}%`, monthLabel(last.period))
        : '';
    },

    async products() {
      const m = state.metric;
      const [top, bottom, cats] = await Promise.all([
        api('products/top', { metric: m, limit: 10 }),
        api('products/bottom', { metric: m, limit: 10 }),
        api('sales/categories'),
      ]);
      const isMoney = m === 'revenue';
      barChart('chart-top-products', top.map((p) => p.name), isMoney ? 'Revenue' : 'Units', top.map((p) => p[m]), { horizontal: true, color: PALETTE[0], money: isMoney });
      barChart('chart-bottom-products', bottom.map((p) => p.name), isMoney ? 'Revenue' : 'Units', bottom.map((p) => p[m]), { horizontal: true, color: PALETTE[4], money: isMoney });
      table('table-categories', [
        { key: 'category', label: 'Category' },
        { key: 'revenue', label: 'Revenue', num: true, fmt: fmtMoney },
        { key: 'units', label: 'Units', num: true, fmt: fmtInt },
        { key: 'orders', label: 'Orders', num: true, fmt: fmtInt },
      ], cats);
    },

    async customers() {
      const order = ['1 order', '2-5 orders', '6-10 orders', '11-20 orders', '21+ orders'];
      const [freq, segs, top] = await Promise.all([api('customers/frequency'), api('customers/segments'), api('customers/top', { limit: 10 })]);
      const byBucket = Object.fromEntries(freq.map((f) => [f.bucket, f.customers]));
      barChart('chart-frequency', order, 'Customers', order.map((b) => byBucket[b] || 0), { color: PALETTE[1], money: false });
      doughnut('chart-segments', segs.map((s) => s.segment), segs.map((s) => s.revenue));
      table('table-customers', [
        { key: 'name', label: 'Customer' },
        { key: 'segment', label: 'Segment' },
        { key: 'city', label: 'City' },
        { key: 'region', label: 'Region' },
        { key: 'orders', label: 'Orders', num: true, fmt: fmtInt },
        { key: 'revenue', label: 'Revenue', num: true, fmt: fmtMoney },
      ], top);
    },

    async regions() {
      const [regions, cities] = await Promise.all([api('regions'), api('regions/cities', { limit: 10 })]);
      barChart('chart-regions', regions.map((r) => r.region), 'Revenue', regions.map((r) => r.revenue), { color: PALETTE[0] });
      barChart('chart-cities', cities.map((c) => c.city), 'Revenue', cities.map((c) => c.revenue), { horizontal: true, color: PALETTE[2] });
      const total = regions.reduce((s, r) => s + Number(r.revenue), 0);
      table('table-regions', [
        { key: 'region', label: 'Region' },
        { key: 'revenue', label: 'Revenue', num: true, fmt: fmtMoney },
        { key: 'share', label: 'Share', num: true },
        { key: 'orders', label: 'Orders', num: true, fmt: fmtInt },
        { key: 'customers', label: 'Customers', num: true, fmt: fmtInt },
      ], regions.map((r) => ({ ...r, share: total ? `${((Number(r.revenue) / total) * 100).toFixed(1)}%` : '–' })));
    },

    async reports() {
      const data = await api('reports', { page: state.page, size: state.size, sort: state.sort, dir: state.dir, search: state.search });
      $('export-link').href = `/api/reports/export?${queryString({ search: state.search })}`;
      const cols = [
        { key: 'order_date', label: 'Date', sort: 'date' },
        { key: 'order_ref', label: 'Order', sort: 'order' },
        { key: 'customer', label: 'Customer', sort: 'customer' },
        { key: 'region', label: 'Region', sort: 'region' },
        { key: 'product', label: 'Product', sort: 'product' },
        { key: 'category', label: 'Category', sort: 'category' },
        { key: 'quantity', label: 'Qty', sort: 'qty', num: true },
        { key: 'revenue', label: 'Revenue', sort: 'revenue', num: true, fmt: (v) => money2.format(Number(v)) },
      ];
      if (!data.rows.length) {
        $('table-report').innerHTML = '<div class="empty">No sales records match the selected filters.</div>';
      } else {
        const head = cols.map((c) => {
          const cls = ['sortable', c.num ? 'num' : '', state.sort === c.sort ? `sorted-${state.dir}` : ''].join(' ');
          return `<th class="${cls}" data-sort="${c.sort}" aria-sort="${state.sort === c.sort ? (state.dir === 'asc' ? 'ascending' : 'descending') : 'none'}">${esc(c.label)}</th>`;
        }).join('');
        const body = data.rows.map((r) => '<tr>' + cols.map((c) =>
          `<td class="${c.num ? 'num' : ''}">${esc(c.fmt ? c.fmt(r[c.key]) : r[c.key])}</td>`).join('') + '</tr>').join('');
        $('table-report').innerHTML = `<table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table>`;
      }
      const from = data.total === 0 ? 0 : data.page * data.size + 1;
      const to = Math.min((data.page + 1) * data.size, data.total);
      $('report-summary').textContent = `${fmtInt(from)}–${fmtInt(to)} of ${fmtInt(data.total)} records · ${money2.format(Number(data.revenue))} revenue`;
      $('prev').disabled = data.page <= 0;
      $('next').disabled = data.page + 1 >= data.pages;
    },
  };

  // ---------- navigation & refresh ----------
  let requestId = 0;

  async function refresh() {
    const id = ++requestId;
    $('error').hidden = true;
    document.body.classList.add('busy');
    try {
      await loaders[state.section]();
    } catch (e) {
      if (id === requestId) {
        $('error').textContent = `Could not load data. Is the backend and database running? (${e.message})`;
        $('error').hidden = false;
      }
    } finally {
      if (id === requestId) document.body.classList.remove('busy');
    }
  }

  function show(section) {
    if (!SECTIONS[section]) section = 'overview';
    state.section = section;
    document.querySelectorAll('.view').forEach((v) => { v.hidden = v.id !== section; });
    document.querySelectorAll('#nav a').forEach((a) => a.classList.toggle('active', a.dataset.section === section));
    $('page-title').textContent = SECTIONS[section].title;
    $('page-sub').textContent = SECTIONS[section].sub;
    document.title = `${SECTIONS[section].title} · Sales Insights`;
    refresh();
  }

  // ---------- init ----------
  async function init() {
    applyChartDefaults();
    window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { applyChartDefaults(); refresh(); });

    try {
      const opts = await (await fetch('/api/filters')).json();
      const fill = (name, values) => values.forEach((v) => form.elements[name].add(new Option(v, v)));
      fill('region', opts.regions);
      fill('category', opts.categories);
      form.elements.from.min = form.elements.to.min = opts.min_date || '';
      form.elements.from.max = form.elements.to.max = opts.max_date || '';
    } catch (e) {
      $('error').textContent = 'Could not reach the backend. Start the Spring Boot app and make sure PostgreSQL is running.';
      $('error').hidden = false;
    }

    form.addEventListener('change', () => { state.page = 0; refresh(); });
    form.addEventListener('reset', () => setTimeout(() => { state.page = 0; refresh(); }));
    form.addEventListener('submit', (e) => e.preventDefault());

    $('product-metric').addEventListener('click', (e) => {
      const b = e.target.closest('button[data-metric]');
      if (!b) return;
      state.metric = b.dataset.metric;
      document.querySelectorAll('#product-metric button').forEach((x) => x.classList.toggle('on', x === b));
      refresh();
    });

    let timer;
    $('report-search').addEventListener('input', (e) => {
      clearTimeout(timer);
      timer = setTimeout(() => { state.search = e.target.value; state.page = 0; refresh(); }, 300);
    });
    $('report-size').addEventListener('change', (e) => { state.size = Number(e.target.value); state.page = 0; refresh(); });
    $('prev').addEventListener('click', () => { state.page = Math.max(0, state.page - 1); refresh(); });
    $('next').addEventListener('click', () => { state.page += 1; refresh(); });
    $('table-report').addEventListener('click', (e) => {
      const th = e.target.closest('th[data-sort]');
      if (!th) return;
      state.dir = state.sort === th.dataset.sort && state.dir === 'desc' ? 'asc' : 'desc';
      state.sort = th.dataset.sort;
      state.page = 0;
      refresh();
    });

    window.addEventListener('hashchange', () => show(location.hash.slice(1)));
    show(location.hash.slice(1));
  }

  document.addEventListener('DOMContentLoaded', init);
})();
