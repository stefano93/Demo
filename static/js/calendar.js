class KarateCalendar {
  constructor(events) {
    this.events = events;
    this.today = new Date();
    this.current = new Date(this.today.getFullYear(), this.today.getMonth(), 1);
    this.eventsByDate = this._groupByDate(events);
    this.months = ['Gennaio','Febbraio','Marzo','Aprile','Maggio','Giugno',
                   'Luglio','Agosto','Settembre','Ottobre','Novembre','Dicembre'];
    this.weekdays = ['Dom','Lun','Mar','Mer','Gio','Ven','Sab'];
  }

  _groupByDate(events) {
    const map = {};
    events.forEach(e => {
      if (!map[e.date]) map[e.date] = [];
      map[e.date].push(e);
    });
    return map;
  }

  _dateStr(y, m, d) {
    return `${y}-${String(m + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
  }

  _categoryClass(cat) {
    const map = { 'gara': 'badge-gara', 'stage': 'badge-stage', 'esame': 'badge-esame', 'evento': 'badge-evento', 'allenamento': 'badge-allenamento' };
    return map[(cat || '').toLowerCase()] || 'badge-evento';
  }

  render() {
    const year  = this.current.getFullYear();
    const month = this.current.getMonth();

    // Update header
    document.getElementById('cal-month-year').textContent = `${this.months[month]} ${year}`;

    const grid = document.getElementById('cal-grid');
    const firstDay = new Date(year, month, 1).getDay();
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const daysInPrev  = new Date(year, month, 0).getDate();

    let html = '';
    let cellCount = 0;

    // Prev month trailing days
    for (let i = firstDay - 1; i >= 0; i--) {
      const d = daysInPrev - i;
      const dateStr = this._dateStr(year, month - 1, d);
      html += this._dayCell(d, dateStr, true);
      cellCount++;
    }

    // Current month days
    const todayStr = this._dateStr(this.today.getFullYear(), this.today.getMonth(), this.today.getDate());
    for (let d = 1; d <= daysInMonth; d++) {
      const dateStr = this._dateStr(year, month, d);
      const isToday = dateStr === todayStr;
      html += this._dayCell(d, dateStr, false, isToday);
      cellCount++;
    }

    // Next month leading days
    let nextDay = 1;
    while (cellCount % 7 !== 0) {
      const dateStr = this._dateStr(year, month + 1, nextDay);
      html += this._dayCell(nextDay++, dateStr, true);
      cellCount++;
    }

    grid.innerHTML = html;

    // Attach click handlers
    grid.querySelectorAll('.calendar-day[data-date]').forEach(cell => {
      cell.addEventListener('click', () => this.showEvents(cell.dataset.date));
    });

    this._updateUpcoming(year, month);
  }

  _dayCell(day, dateStr, otherMonth, isToday) {
    const events = this.eventsByDate[dateStr] || [];
    const hasEvents = events.length > 0;
    let cls = 'calendar-day';
    if (otherMonth) cls += ' other-month';
    if (isToday)    cls += ' today';
    if (hasEvents)  cls += ' has-events';

    let inner = `<div class="day-number">${day}</div>`;
    if (hasEvents) {
      const preview = events[0].title.slice(0, 14) + (events[0].title.length > 14 ? '…' : '');
      inner += `<div class="day-event-preview">${preview}</div>`;
      if (events.length > 1) inner += `<div class="day-dot"></div>`;
    }

    return `<div class="${cls}" data-date="${dateStr}" title="${events.map(e => e.title).join(', ')}">${inner}</div>`;
  }

  showEvents(dateStr) {
    const events = this.eventsByDate[dateStr] || [];
    const panel = document.getElementById('event-detail-panel');
    const content = document.getElementById('event-detail-content');
    if (!panel || !content) return;

    if (!events.length) {
      panel.classList.remove('visible');
      return;
    }

    const [y, m, d] = dateStr.split('-');
    const dateFormatted = `${parseInt(d)} ${this.months[parseInt(m) - 1]} ${y}`;

    content.innerHTML = events.map(e => `
      <div class="event-list-item mb-3">
        <div class="d-flex align-items-start justify-content-between gap-2 mb-2">
          <h6 class="mb-0">${e.title}</h6>
          <span class="event-badge ${this._categoryClass(e.category)}">${e.category}</span>
        </div>
        <p style="font-size:.88rem;color:var(--text-muted);margin-bottom:.5rem">${e.description}</p>
        <div class="event-meta">
          <span>🕐 ${e.time || 'Da definire'}</span>
          <span>📍 ${e.location}</span>
        </div>
      </div>
    `).join('');

    document.getElementById('event-detail-date').textContent = dateFormatted;
    panel.classList.add('visible');
    panel.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }

  _updateUpcoming(year, month) {
    const list = document.getElementById('upcoming-events-list');
    if (!list) return;

    const startStr = this._dateStr(year, month, 1);
    const endStr   = this._dateStr(year, month + 1, 0);

    const monthEvents = this.events
      .filter(e => e.date >= startStr && e.date <= endStr)
      .sort((a, b) => a.date.localeCompare(b.date));

    if (!monthEvents.length) {
      list.innerHTML = '<p style="color:var(--text-muted);font-size:.9rem;text-align:center;padding:1rem">Nessun evento questo mese</p>';
      return;
    }

    const months = this.months;
    list.innerHTML = monthEvents.map(e => {
      const [y, m, d] = e.date.split('-');
      return `
        <div class="event-list-item" style="cursor:pointer" onclick="cal.showEvents('${e.date}')">
          <div class="d-flex justify-content-between align-items-start gap-2">
            <div>
              <h6>${e.title}</h6>
              <small>📅 ${parseInt(d)} ${months[parseInt(m)-1]} • 🕐 ${e.time || 'TBD'}</small><br>
              <small>📍 ${e.location}</small>
            </div>
            <span class="event-badge ${this._categoryClass(e.category)}">${e.category}</span>
          </div>
        </div>
      `;
    }).join('');
  }

  prevMonth() {
    this.current.setMonth(this.current.getMonth() - 1);
    this.render();
    document.getElementById('event-detail-panel')?.classList.remove('visible');
  }

  nextMonth() {
    this.current.setMonth(this.current.getMonth() + 1);
    this.render();
    document.getElementById('event-detail-panel')?.classList.remove('visible');
  }
}

let cal;

document.addEventListener('DOMContentLoaded', async () => {
  const calGrid = document.getElementById('cal-grid');
  if (!calGrid) return;

  try {
    const res = await fetch('/api/events');
    const events = await res.json();
    cal = new KarateCalendar(events);
    cal.render();

    document.getElementById('cal-prev').addEventListener('click', () => cal.prevMonth());
    document.getElementById('cal-next').addEventListener('click', () => cal.nextMonth());
    document.getElementById('cal-today').addEventListener('click', () => {
      cal.current = new Date(cal.today.getFullYear(), cal.today.getMonth(), 1);
      cal.render();
    });
  } catch (err) {
    calGrid.innerHTML = '<p style="color:var(--text-muted);padding:2rem;text-align:center">Errore nel caricamento degli eventi.</p>';
  }
});
