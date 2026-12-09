'use strict';

/* =====================================================================
   FreshFruit - bo-core.js (nạp ở mọi trang admin)
   Back-office vận hành kho: vai trò giả lập, menu theo vai trò,
   tiện ích form / bảng / modal dùng chung. Dữ liệu mock nằm ở bo-data.js.
   ===================================================================== */

const BO_KEY = 'ff_bo_db_v1';
const BO_ROLES = {
    owner: { label: 'Shop Owner', user: 'Trần Thị Mai' },
    staff: { label: 'Staff kho', user: 'Lê Văn Hùng' }
};
const boRole = () => (localStorage.getItem('ff_bo_role') in BO_ROLES ? localStorage.getItem('ff_bo_role') : 'owner');
const boUser = () => `${BO_ROLES[boRole()].user} (${BO_ROLES[boRole()].label})`;
const boSimError = () => localStorage.getItem('ff_bo_sim_error') === '1';
const boPages = {}; // data-page -> hàm khởi tạo, do bo-catalog.js / bo-warehouse.js / bo-report.js gán

/* ---------------- Lỗi nghiệp vụ (server từ chối) ---------------- */
class BoError extends Error {
    constructor(message, field, extra = {}) { super(message); this.field = field; Object.assign(this, extra); }
}
const boEnsure = (ok, message, field) => { if (!ok) throw new BoError(message, field); };

/* ---------------- Định dạng ---------------- */
const boPad = (n) => String(n).padStart(2, '0');
const boYmd = (offset = 0) => {
    const d = new Date(); d.setDate(d.getDate() + offset);
    return `${d.getFullYear()}-${boPad(d.getMonth() + 1)}-${boPad(d.getDate())}`;
};
const boYmdOf = (iso) => { const d = new Date(iso); return `${d.getFullYear()}-${boPad(d.getMonth() + 1)}-${boPad(d.getDate())}`; };
// dd/MM/yyyy cho cả chuỗi ngày (yyyy-MM-dd) lẫn ISO
const boDate = (v) => {
    if (!v) return '';
    if (String(v).length === 10) return `${v.slice(8)}/${v.slice(5, 7)}/${v.slice(0, 4)}`;
    const d = new Date(v);
    return `${boPad(d.getDate())}/${boPad(d.getMonth() + 1)}/${d.getFullYear()}`;
};
const boDateTime = (v) => { const d = new Date(v); return `${boDate(v)} ${boPad(d.getHours())}:${boPad(d.getMinutes())}`; };
const boNum = (n) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(n);
const boKg = (n) => `${boNum(n)} kg`;
const boQuery = () => new URLSearchParams(location.search);
const boVal = (sel) => ($(sel)?.value || '').trim();

/* ---------------- Thông báo sau khi chuyển trang ---------------- */
const boFlash = (msg, type = 'success') => sessionStorage.setItem('ff_bo_flash', JSON.stringify({ msg, type }));

/* ---------------- HTML nhỏ ---------------- */
const boOpt = (items, selected, placeholder) =>
    (placeholder === undefined ? '' : `<option value="">${esc(placeholder)}</option>`) +
    items.map(([v, l, disabled]) => `<option value="${esc(v)}" ${String(v) === String(selected) ? 'selected' : ''} ${disabled ? 'disabled' : ''}>${esc(l)}</option>`).join('');
const boField = (name, label, control, hint = '', cls = '') =>
    `<div class="field ${cls}" data-field="${name}"><label for="f-${name}">${label}</label>${control}${hint ? `<small>${hint}</small>` : ''}</div>`;
const boBadge = ([label, kind]) => `<span class="badge ${kind ? 'badge-' + kind : ''}">${esc(label)}</span>`;
const boLink = (page, qs = '') => `/admin/van-hanh/${page}${qs ? '?' + qs : ''}`;

// Mã QR minh họa (không quét được): dựng từ băm của chuỗi để mỗi lô + SKU ra một hình riêng.
function boQr(text) {
    let h = 2166136261;
    for (const c of text) h = Math.imul(h ^ c.charCodeAt(0), 16777619) >>> 0;
    const finder = (r, c) => [[0, 0], [0, 14], [14, 0]].some(([r0, c0]) => {
        const dr = r - r0, dc = c - c0;
        if (dr < 0 || dc < 0 || dr > 6 || dc > 6) return false;
        return dr === 0 || dr === 6 || dc === 0 || dc === 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4);
    });
    const inFinderZone = (r, c) => [[0, 0], [0, 14], [14, 0]].some(([r0, c0]) => r >= r0 - 1 && r <= r0 + 7 && c >= c0 - 1 && c <= c0 + 7);
    let cells = '';
    for (let r = 0; r < 21; r++) for (let c = 0; c < 21; c++) {
        h = (Math.imul(h, 1103515245) + 12345) >>> 0;
        const on = inFinderZone(r, c) ? finder(r, c) : (h >>> 16) % 2 === 0;
        cells += `<i class="${on ? 'on' : ''}"></i>`;
    }
    return `<div class="qr" role="img" aria-label="Mã QR minh họa của ${esc(text)}">${cells}</div>`;
}

/* ---------------- Lỗi hiện ngay tại trường / nút gây lỗi ---------------- */
function boClear(root = document) {
    $$('[data-err]', root).forEach((e) => e.remove());
    $$('.invalid', root).forEach((e) => e.classList.remove('invalid'));
}
// err.field khớp [data-field] thì hiện dưới trường; không thì hiện ngay sau nút `anchor`; cuối cùng mới toast.
function boFail(root, err, anchor) {
    if (!(err instanceof BoError)) { console.error(err); toast('Có lỗi không xác định, xem console.', 'error'); return; }
    const html = err.html || esc(err.message);
    const f = err.field && root.querySelector(`[data-field="${err.field}"]`);
    if (f) {
        f.querySelector('.input,.select,.textarea')?.classList.add('invalid');
        f.insertAdjacentHTML('beforeend', `<small class="text-danger" data-err role="alert">${html}</small>`);
        f.querySelector('input,select,textarea')?.focus();
    } else if (anchor) {
        anchor.insertAdjacentHTML('afterend', `<div class="small text-danger" data-err role="alert">${html}</div>`);
    } else toast(err.message, 'error');
}

/* ---------------- Modal ---------------- */
function boModal(id, title, body, footer = '', small = false) {
    let m = document.getElementById(id);
    if (!m) { m = document.createElement('div'); m.className = 'modal-backdrop'; m.id = id; document.body.appendChild(m); }
    m.innerHTML = `<div class="modal ${small ? 'modal-sm' : ''}" role="dialog" aria-modal="true" aria-labelledby="${id}-t">
        <div class="modal-header"><h3 id="${id}-t">${esc(title)}</h3><button class="btn btn-ghost btn-sm" type="button" data-modal-close>Đóng</button></div>
        <div class="modal-body">${body}</div>${footer ? `<div class="modal-footer">${footer}</div>` : ''}</div>`;
    m.classList.add('open');
    return m;
}
const boCancelBtn = '<button class="btn btn-outline" type="button" data-modal-close>Hủy</button>';
// message là HTML: người gọi tự esc() phần dữ liệu.
function boConfirm({ title = 'Xác nhận', message, okText = 'Đồng ý', danger = false, onOk }) {
    const m = boModal('boConfirm', title, `<p>${message}</p>`,
        `${boCancelBtn}<button class="btn ${danger ? 'btn-danger' : 'btn-primary'}" type="button" data-ok>${esc(okText)}</button>`, true);
    m.querySelector('[data-ok]').addEventListener('click', () => { m.classList.remove('open'); onOk(); });
}

/* ---------------- Ủy quyền click theo data-act ---------------- */
function boOn(root, handlers) {
    root.addEventListener('click', (e) => {
        const b = e.target.closest('[data-act]');
        if (!b || b.disabled || !root.contains(b)) return;
        const h = handlers[b.dataset.act];
        if (!h) return;
        boClear(b.closest('tr, .card, .modal-body') || root);
        h(b.dataset.id, b, b.closest('.cell-actions') || b);
    });
}

/* ---------------- Bảng: tải, rỗng, lỗi, phân trang, lọc giữ theo URL ---------------- */
const boTableHtml = (id, heads) =>
    `<div class="card"><div class="table-wrap"><table class="data-table"><thead><tr>${heads.map((h) => `<th>${h}</th>`).join('')}</tr></thead>
     <tbody id="${id}"></tbody></table></div><div class="pagination" id="${id}-pager"></div></div>`;

// rows(): trả mảng đã lọc (đọc giá trị từ ô lọc). row(item): trả <tr>. filters: [[selector, tham số URL]].
function boTable({ id, cols, rows, row, size = 8, filters = [], count, unit = 'bản ghi', empty = 'Không có dữ liệu phù hợp.', emptyHtml = '' }) {
    const body = $('#' + id), pager = $(`#${id}-pager`);
    const q = boQuery();
    let page = Number(q.get('trang')) || 1;
    const setParam = (k, v) => {
        const u = new URL(location.href);
        v ? u.searchParams.set(k, v) : u.searchParams.delete(k);
        history.replaceState(null, '', u);
    };
    const status = (html) => { body.innerHTML = `<tr><td colspan="${cols}" class="empty-state">${html}</td></tr>`; pager.innerHTML = ''; };

    function draw() {
        let list;
        try {
            if (boSimError()) throw new BoError('Không tải được dữ liệu (đang bật mô phỏng lỗi).');
            list = rows();
        } catch (e) {
            if (count) $(count).textContent = '';
            return status(`<p>${esc(e.message)}</p><button class="btn btn-outline" type="button" data-retry>Thử lại</button>`);
        }
        const pages = Math.max(1, Math.ceil(list.length / size));
        page = Math.min(Math.max(1, page), pages);
        if (count) $(count).textContent = `${list.length} ${unit}`;
        if (!list.length) return status(`<p>${esc(empty)}</p>${emptyHtml}`);
        body.innerHTML = list.slice((page - 1) * size, page * size).map(row).join('');
        pager.innerHTML = pages <= 1 ? '' :
            `<button type="button" data-p="${page - 1}" ${page === 1 ? 'disabled' : ''}>Trước</button>` +
            Array.from({ length: pages }, (_, i) => `<button type="button" data-p="${i + 1}" class="${i + 1 === page ? 'active' : ''}">${i + 1}</button>`).join('') +
            `<button type="button" data-p="${page + 1}" ${page === pages ? 'disabled' : ''}>Sau</button>`;
    }
    pager.addEventListener('click', (e) => {
        const b = e.target.closest('[data-p]');
        if (!b || b.disabled) return;
        page = Number(b.dataset.p); setParam('trang', page > 1 ? page : ''); draw();
    });
    body.addEventListener('click', (e) => { if (e.target.closest('[data-retry]')) load(); });
    filters.forEach(([sel, key]) => {
        const el = $(sel);
        if (q.get(key) !== null) el.value = q.get(key);
        el.addEventListener(el.tagName === 'INPUT' && el.type !== 'date' ? 'input' : 'change', () => {
            setParam(key, el.value); setParam('trang', ''); page = 1; draw();
        });
    });
    function load() { status('<p>Đang tải...</p>'); setTimeout(draw, 250); }
    load();
    return { refresh: draw };
}

/* ---------------- Tải CSV ---------------- */
function boCsv(filename, headers, data) {
    const cell = (v) => `"${String(v ?? '').replace(/"/g, '""')}"`;
    const text = '﻿' + [headers, ...data].map((r) => r.map(cell).join(',')).join('\r\n');
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([text], { type: 'text/csv;charset=utf-8' }));
    a.download = filename;
    a.click();
    URL.revokeObjectURL(a.href);
}

/* ---------------- Khởi chạy ---------------- */
document.addEventListener('DOMContentLoaded', () => {
    const page = document.body.dataset.page || '';
    const onBo = page.startsWith('bo-');
    const role = boRole();
    const roleBox = $('.role-switch');

    if (!onBo) { if (roleBox) roleBox.style.display = 'none'; return; }

    // Menu: chỉ giữ mục có data-roles chứa vai trò hiện tại (mục cũ của demo không có data-roles nên bị ẩn).
    $$('.sidebar nav > *').forEach((el) => {
        const r = (el.dataset.roles || '').split(' ');
        el.style.display = r.includes('all') || r.includes(role) ? '' : 'none';
    });
    const sel = $('#boRole');
    sel.value = role;
    sel.addEventListener('change', () => { localStorage.setItem('ff_bo_role', sel.value); location.reload(); });
    const sim = $('#boSimError');
    sim.checked = boSimError();
    sim.addEventListener('change', () => { localStorage.setItem('ff_bo_sim_error', sim.checked ? '1' : '0'); location.reload(); });
    $('#boReset').addEventListener('click', () => boConfirm({
        title: 'Đặt lại dữ liệu mẫu',
        message: 'Toàn bộ thay đổi bạn đã làm trong bản demo sẽ mất và dữ liệu quay về ban đầu.',
        okText: 'Đặt lại', danger: true,
        onOk: () => { localStorage.removeItem(BO_KEY); location.reload(); }
    }));

    // Header: hiện người dùng theo vai trò giả lập.
    const chip = $('.user-chip');
    if (chip) {
        $('.avatar', chip).textContent = initials(BO_ROLES[role].user);
        $('.name', chip).innerHTML = `${esc(BO_ROLES[role].user)}<small>${BO_ROLES[role].label}</small>`;
    }

    const flash = sessionStorage.getItem('ff_bo_flash');
    if (flash) { sessionStorage.removeItem('ff_bo_flash'); const f = JSON.parse(flash); toast(f.msg, f.type); }

    const allowed = (document.body.dataset.roles || 'owner staff').split(' ');
    if (!allowed.includes(role)) {
        const other = Object.keys(BO_ROLES).find((r) => allowed.includes(r));
        $('#boApp').innerHTML = `<div class="card"><div class="empty-state"><p>Màn này chỉ dành cho ${BO_ROLES[other].label}. Vai trò hiện tại là ${BO_ROLES[role].label}.</p>
            <button class="btn btn-primary" type="button" id="boSwitch">Chuyển sang ${BO_ROLES[other].label}</button></div></div>`;
        $('#boSwitch').addEventListener('click', () => { localStorage.setItem('ff_bo_role', other); location.reload(); });
        return;
    }
    boPages[page]?.();
});
