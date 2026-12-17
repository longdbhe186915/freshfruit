'use strict';

/* Tiện ích giao diện dùng chung cho mọi trang. Không chứa dữ liệu mock. */

/* ---------------- Tiện ích chung ---------------- */
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

/* Hiện / ẩn mật khẩu: nút [data-toggle-password="<id input>"] */
document.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-toggle-password]');
    if (!btn) return;
    const input = document.getElementById(btn.getAttribute('data-toggle-password'));
    if (!input) return;
    const show = input.type === 'password';
    input.type = show ? 'text' : 'password';
    btn.textContent = show ? 'Ẩn' : 'Hiện';
    btn.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
});
const money = (n) => new Intl.NumberFormat('vi-VN').format(Math.round(n || 0)) + ' đ';
// Số lượng, điểm, hệ số: không có đơn vị tiền, tối đa 3 số lẻ.
const num = (n) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 3 }).format(n ?? 0);
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const boDau = (s) => String(s ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase();
const khopTuKhoa = (text, q) => !q || !String(q).trim() || boDau(text).includes(boDau(q).trim());
// shortcut: dữ liệu mẫu dùng chung plant_type_id, chuyển sang mã loại quả khi danh mục có mã riêng.
const compoundFruits = new Set([
    'dau tam', 'dau da', 'dua hau', 'dua luoi', 'dua le', 'dua gang', 'dua chuot',
    'chanh day', 'chanh leo', 'hong xiem', 'tao tau', 'tao meo', 'thanh long',
    'sau rieng', 'mang cut', 'vu sua', 'chom chom', 'so ri', 'bon bon', 'xuan dao',
    'ma cau', 'viet quat', 'phuc bon'
]);

function fruitLabel(name) {
    const words = String(name ?? '').normalize('NFC').trim().replace(/^(quả|trái)\s+/i, '').match(/[\p{L}\d]+/gu) || [];
    const pair = words.slice(0, 2).join(' ');
    return compoundFruits.has(boDau(pair)) ? pair : words[0] || '';
}

function fruitGroup(name) {
    const label = fruitLabel(name).toLowerCase();
    return ['dừa', 'dứa', 'dưa'].includes(label) ? label : boDau(label);
}

const fmtDate = (d) => new Date(d).toLocaleDateString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' });
const todayISO = () => new Date().toISOString().slice(0, 10);

function toast(message, type = 'success') {
    let stack = $('#toastStack');
    if (!stack) {
        stack = document.createElement('div');
        stack.id = 'toastStack';
        stack.className = 'toast-stack';
        document.body.appendChild(stack);
    }
    const el = document.createElement('div');
    el.className = 'toast ' + type;
    el.textContent = message;
    stack.appendChild(el);
    setTimeout(() => {
        el.style.transition = 'opacity .2s';
        el.style.opacity = '0';
        setTimeout(() => el.remove(), 220);
    }, 2800);
}

/* ---------------- Modal / dropdown dùng chung ---------------- */
function syncAriaExpanded() {
    $$('[data-dropdown-toggle]').forEach((btn) => {
        btn.setAttribute('aria-expanded', String(Boolean(btn.closest('.dropdown')?.classList.contains('open'))));
    });
    $$('[data-body-toggle]').forEach((btn) => {
        btn.setAttribute('aria-expanded', String(document.body.classList.contains(btn.dataset.bodyToggle)));
    });
}

function openModal(id) {
    const m = document.getElementById(id);
    if (!m) return;
    m.classList.add('open');
    m.querySelector('a, button:not([disabled]), input')?.focus();
}
function closeModalFrom(el) {
    el.closest('.modal-backdrop')?.classList.remove('open');
}

let confirmCallback = null;
function openConfirm(message, onOk) {
    if (!$('#confirmModal')) {
        const div = document.createElement('div');
        div.className = 'modal-backdrop';
        div.id = 'confirmModal';
        div.innerHTML = `
            <div class="modal modal-sm" role="dialog" aria-modal="true" aria-labelledby="confirmTitle">
                <div class="modal-header"><h3 id="confirmTitle">Xác nhận xóa</h3></div>
                <div class="modal-body"><p id="confirmMessage"></p></div>
                <div class="modal-footer">
                    <button class="btn btn-outline" type="button" data-modal-close>Hủy</button>
                    <button class="btn btn-danger" type="button" id="confirmOk">Xóa</button>
                </div>
            </div>`;
        document.body.appendChild(div);
    }
    confirmCallback = onOk;
    $('#confirmMessage').textContent = message;
    openModal('confirmModal');
}

document.addEventListener('click', (e) => {
    const closer = e.target.closest('[data-modal-close]');
    if (closer) { closeModalFrom(closer); return; }

    if (e.target.classList.contains('modal-backdrop')) { e.target.classList.remove('open'); return; }

    if (e.target.id === 'confirmOk' && confirmCallback) {
        const cb = confirmCallback;
        confirmCallback = null;
        $('#confirmModal')?.classList.remove('open');
        cb();
        return;
    }

    const toggle = e.target.closest('[data-dropdown-toggle]');
    $$('.dropdown.open').forEach((d) => { if (!toggle || !d.contains(toggle)) d.classList.remove('open'); });
    if (toggle) toggle.closest('.dropdown').classList.toggle('open');
    if (document.body.classList.contains('nav-open')
            && !e.target.closest('[data-body-toggle="nav-open"]')
            && !e.target.closest('#customerMainNav')) {
        document.body.classList.remove('nav-open');
    }
    syncAriaExpanded();
});

document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    $$('.modal-backdrop.open').forEach((m) => m.classList.remove('open'));
    $$('.dropdown.open').forEach((d) => d.classList.remove('open'));
    document.body.classList.remove('nav-open', 'sidebar-open');
    syncAriaExpanded();
});

/* ---------------- Phân trang ---------------- */
function renderPagination(container, current, totalPages, onChange) {
    if (!container) return;
    if (totalPages <= 1) { container.innerHTML = ''; return; }
    const btn = (label, page, opts = {}) =>
        `<button type="button" data-page-btn="${page}" ${opts.disabled ? 'disabled' : ''} class="${opts.active ? 'active' : ''}">${label}</button>`;
    let html = btn('‹', current - 1, { disabled: current === 1 });
    for (let p = 1; p <= totalPages; p++) html += btn(p, p, { active: p === current });
    html += btn('›', current + 1, { disabled: current === totalPages });
    container.innerHTML = html;
    $$('[data-page-btn]', container).forEach((b) =>
        b.addEventListener('click', () => {
            const p = Number(b.dataset.pageBtn);
            if (p >= 1 && p <= totalPages && p !== current) onChange(p);
        })
    );
}


/* ---------------- Hành vi khai báo bằng data-* trong HTML ---------------- */
// Luồng: HTML đặt data-body-toggle / data-body-remove / data-demo-toast, click nổi lên document và xử lý tại đây.
document.addEventListener('click', (e) => {
    const toggle = e.target.closest('[data-body-toggle]');
    if (toggle) {
        document.body.classList.toggle(toggle.dataset.bodyToggle);
        syncAriaExpanded();
    }
    const remove = e.target.closest('[data-body-remove]');
    if (remove) {
        document.body.classList.remove(remove.dataset.bodyRemove);
        syncAriaExpanded();
    }
    const demo = e.target.closest('[data-demo-toast]');
    if (demo) toast(demo.dataset.demoToast, 'warning');
});
document.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && e.target.matches('[data-demo-search]')) toast('Tìm kiếm demo: ' + e.target.value, 'warning');
});

// Độ rộng/cao theo dữ liệu (biểu đồ, thanh tiến độ): JS ghi data-width / data-height, ở đây đổi thành kích thước thật
// mỗi khi nội dung được chèn vào trang, nên HTML không cần style="...".
function applySizes() {
    $$('[data-width]').forEach((el) => { el.style.width = el.dataset.width + '%'; });
    $$('[data-height]').forEach((el) => { el.style.height = el.dataset.height + '%'; });
}
new MutationObserver(applySizes).observe(document.documentElement, { childList: true, subtree: true });
applySizes();

/* ---------------- Khách chưa đăng nhập ---------------- */
// Luồng: layout/customer chỉ in #loginModal cho khách. Khách bấm link cần đăng nhập thì mở hộp thoại, ở lại trang.
// Danh sách trang công khai phải khớp SecurityConfig (server vẫn là nơi chặn thật).
const PUBLIC_PATHS = new RegExp('^/($|san-pham(/[^/]*)?$|combo/[0-9]+$|gio-hang$|dang-nhap$|dang-ky$|quen-mat-khau$|xac-nhan-otp$)');
if (document.getElementById('loginModal')) {
    document.addEventListener('click', (e) => {
        const link = e.target.closest('a[href]');
        if (!link || link.origin !== location.origin || PUBLIC_PATHS.test(link.pathname)) return;
        e.preventDefault();
        openModal('loginModal');
    });
    if (new URLSearchParams(location.search).has('required')) openModal('loginModal');
}
