'use strict';

/* =====================================================================
   FreshFruit - thanh-toan-cau-hinh.js (Long)
   Giỏ hàng, đặt hàng, thanh toán, duyệt đơn, ngoại lệ thanh toán, cấu hình bán hàng.
   Dữ liệu MOCK trong localStorage, chưa gọi API.
   Dùng lại tiện ích và dữ liệu mẫu của cua-hang.js ($, money, esc, toast, PRODUCTS, getCart...).
   Mỗi trang khai báo <body data-page="ord-..."> và chỉ chạy phần init của mình.
   ===================================================================== */

/* ---------------- Hằng số, theo DB crms_swp ---------------- */
const ORD_KEY = 'ff_ord_orders_v2';
const ORD_SETTINGS_KEY = 'ff_ord_settings_v2';
const ORD_TXN_KEY = 'ff_ord_txns_v2';

STATUS.delivery_failed = { label: 'Giao thất bại', badge: 'danger' };

const PAY_STATUS = {
    unpaid: { label: 'Chưa thanh toán', badge: 'warning' },
    paid: { label: 'Đã thanh toán', badge: 'success' },
    expired: { label: 'Hết hạn thanh toán', badge: 'danger' },
    refunded_outside: { label: 'Đã hoàn tiền ngoài hệ thống', badge: 'info' }
};
const payBadge = (s) => {
    const st = PAY_STATUS[s] || { label: s, badge: '' };
    return `<span class="badge badge-${st.badge}">${st.label}</span>`;
};
const TXN_EXCEPTION = {
    late_payment: 'Thanh toán trễ',
    amount_mismatch: 'Sai số tiền',
    paid_after_cancel: 'Trả tiền sau khi hủy'
};

// Giá trị mặc định lấy từ seed app_settings của crms_swp.
const DEFAULT_SETTINGS = {
    store_open_time: '07:00',
    store_close_time: '21:00',
    order_hold_minutes: 30,
    auto_complete_after_hours: 48,
    free_ship_threshold: 300000,
    max_orders_per_slot: 20
};
// shortcut: số đơn đã chiếm khung giờ là số giả, thay bằng v_slot_usage khi có API.

/* ---------------- Tiện ích ---------------- */
function loadJson(key, fallback) {
    try {
        const v = JSON.parse(localStorage.getItem(key));
        return v ?? fallback;
    } catch {
        return fallback;
    }
}
const saveJson = (key, value) => localStorage.setItem(key, JSON.stringify(value));
const fmtDateTime = (d) => new Date(d).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
const fmtTime = (d) => new Date(d).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
// Ngày theo giờ máy người dùng (todayISO của cua-hang.js dùng UTC, lệch ngày sau 0h ở Việt Nam).
const queryParam = (name) => new URLSearchParams(location.search).get(name);

const getSettings = () => ({ ...DEFAULT_SETTINGS, ...loadJson(ORD_SETTINGS_KEY, {}) });

function storeState(now = new Date()) {
    const s = getSettings();
    const hm = now.toTimeString().slice(0, 5);
    return { open: hm >= s.store_open_time && hm < s.store_close_time, openAt: s.store_open_time, closeAt: s.store_close_time };
}

/* ---------------- Dữ liệu đơn hàng mock ---------------- */

function seedOrders() {
    return [];
}

function seedTxns() {
    return [];
}

function changeStatus(o, to, by, reason) {
    o.history.push({ from: o.status, to, at: new Date().toISOString(), by, reason: reason || null });
    o.status = to;
    o.statusReason = reason || null;
}

// Job hủy đơn quá hạn thanh toán (mô phỏng).
// shortcut: chạy ở trình duyệt mỗi khi đọc đơn, thay bằng scheduled job phía server.
function expireOverdue(orders) {
    let changed = false;
    orders.forEach((o) => {
        if (o.status === 'pending_payment' && o.dueAt && new Date(o.dueAt) < new Date()) {
            changeStatus(o, 'cancelled', 'Hệ thống', 'Quá hạn thanh toán.');
            o.payStatus = 'expired';
            changed = true;
        }
    });
    return changed;
}

function getOrders() {
    let orders = loadJson(ORD_KEY, null);
    const fresh = !Array.isArray(orders);
    if (fresh) orders = seedOrders();
    if (expireOverdue(orders) || fresh) saveJson(ORD_KEY, orders);
    return orders;
}
const findOrder = (code) => getOrders().find((o) => o.code === code);

function orderTotals(o) {
    const subtotal = o.items.reduce((s, i) => s + i.qty * i.price, 0);
    return { subtotal, total: Math.max(0, subtotal + o.shipFee - o.voucherDiscount - o.pointsDiscount) };
}

// Thanh toán dạng chữ ngắn: COD chưa trả là bình thường, không cần badge.
const canPayNow = (o) => o.status === 'pending_payment' && o.dueAt && new Date(o.dueAt) > new Date();

const notFoundHtml = (text, href, label) => `<div class="card empty-state">${esc(text)}
    <div class="mt-16"><a href="${href}" class="btn btn-primary">${label}</a></div></div>`;

/* =====================================================================
   KẾT QUẢ THANH TOÁN (chỉ đọc)
   ===================================================================== */
function initOrdPayResult() {
    const code = queryParam('ma');
    const o = code && findOrder(code);
    const root = $('#resultRoot');
    if (!o) {
        root.innerHTML = notFoundHtml('Không tìm thấy đơn hàng.', '/don-hang-cua-toi', 'Xem đơn hàng của tôi');
        return;
    }
    const total = money(orderTotals(o).total);
    let title;
    let body;
    let actions = '';
    if (o.payStatus === 'paid') {
        title = 'Thanh toán thành công';
        body = `<div class="notice notice-info">Cửa hàng đã nhận ${total} cho đơn ${esc(o.code)}. Đơn đang chờ cửa hàng xác nhận.</div>`;
    } else if (canPayNow(o)) {
        title = 'Chưa nhận được thanh toán';
        body = `<div class="notice notice-warning">Giao dịch chưa hoàn tất. Đơn vẫn được giữ đến ${fmtTime(o.dueAt)}, bạn có thể thanh toán lại.</div>`;
        actions = `<a href="/dat-hang/thanh-cong?ma=${encodeURIComponent(o.code)}" class="btn btn-primary">Thanh toán lại</a>`;
    } else {
        title = 'Đơn đã hết hạn thanh toán';
        body = `<div class="notice notice-danger">Đơn ${esc(o.code)} đã bị hủy vì quá hạn thanh toán. Nếu tài khoản của bạn đã bị trừ tiền, cửa hàng sẽ liên hệ để hoàn tiền.</div>`;
    }
    root.innerHTML = `
        <section class="card">
            <div class="card-header"><h3>${title}</h3>${payBadge(o.payStatus)}</div>
            <div class="card-body">
                ${body}
                <div class="summary-list">
                    <div class="summary-row"><span class="muted">Mã đơn</span><strong>${esc(o.code)}</strong></div>
                    <div class="summary-row"><span class="muted">Số tiền</span><strong>${total}</strong></div>
                    <div class="summary-row"><span class="muted">Trạng thái đơn</span>${statusBadge(o.status)}</div>
                </div>
                <p class="small muted mt-16">Trang này chỉ hiển thị trạng thái. Kết quả chính thức do cổng thanh toán báo về cửa hàng.</p>
                <div class="mt-16 row row-wrap">
                    ${actions}
                    <a href="/don-hang-cua-toi/${encodeURIComponent(o.code)}" class="btn btn-outline">Xem chi tiết đơn</a>
                    <a href="/san-pham" class="btn btn-ghost">Tiếp tục mua sắm</a>
                </div>
            </div>
        </section>`;
}

/* =====================================================================
   ADMIN: NGOẠI LỆ THANH TOÁN
   ===================================================================== */
function getTxns() {
    let list = loadJson(ORD_TXN_KEY, null);
    if (!Array.isArray(list)) { list = seedTxns(); saveJson(ORD_TXN_KEY, list); }
    return list;
}

const TXN_HINT = {
    late_payment: 'Khách trả sau khi đơn đã quá hạn. Liên hệ khách: đặt lại đơn mới hoặc hoàn tiền ngoài hệ thống.',
    amount_mismatch: 'Số tiền nhận khác tổng đơn. Đối chiếu với cổng thanh toán trước khi xác nhận đơn.',
    paid_after_cancel: 'Khách trả tiền cho đơn đã hủy. Hoàn tiền cho khách ngoài hệ thống.'
};

function initOrdAdminPayExceptions() {
    let current = null;
    $('#excType').innerHTML = '<option value="">Mọi loại ngoại lệ</option>' +
        Object.entries(TXN_EXCEPTION).map(([k, v]) => `<option value="${k}">${v}</option>`).join('');

    function render() {
        const all = getTxns();
        const type = $('#excType').value;
        const state = $('#excState').value;
        const list = all
            .filter((t) => !type || t.type === type)
            .filter((t) => !state || (state === 'open' ? !t.handled : !!t.handled))
            .sort((a, b) => new Date(b.at) - new Date(a.at));
        $('#excOpenCount').textContent = all.filter((t) => !t.handled).length;
        $('#excDoneCount').textContent = all.filter((t) => t.handled).length;
        $('#excCount').textContent = `${list.length} giao dịch`;
        $('#excTableBody').innerHTML = list.length ? list.map((t) => `
            <tr>
                <td><strong>${esc(t.ref)}</strong><div class="small muted">${fmtDateTime(t.at)}</div></td>
                <td>${esc(t.orderCode)}</td>
                <td><span class="badge badge-warning">${TXN_EXCEPTION[t.type]}</span></td>
                <td>${money(t.amount)}</td>
                <td>${money(t.orderTotal)}${t.amount !== t.orderTotal ? `<div class="small text-danger">Lệch ${money(t.amount - t.orderTotal)}</div>` : ''}</td>
                <td>${t.handled ? '<span class="badge badge-success">Đã xử lý</span>' : '<span class="badge badge-danger">Chưa xử lý</span>'}</td>
                <td class="cell-actions"><button class="btn ${t.handled ? 'btn-outline' : 'btn-primary'} btn-sm" type="button" data-txn="${esc(t.ref)}">${t.handled ? 'Xem' : 'Xử lý'}</button></td>
            </tr>`).join('') : '<tr><td colspan="7" class="empty-state">Không có giao dịch phù hợp.</td></tr>';
    }

    $('#excTableBody').addEventListener('click', (e) => {
        const b = e.target.closest('[data-txn]');
        const t = b && getTxns().find((x) => x.ref === b.dataset.txn);
        if (!t) return;
        current = t.ref;
        $('#excModalTitle').textContent = `Giao dịch ${t.ref}`;
        $('#excInfo').innerHTML = `
            <div class="notice notice-warning">${TXN_HINT[t.type]}</div>
            <div class="summary-list">
                <div class="summary-row"><span class="muted">Mã đơn</span><strong>${esc(t.orderCode)}</strong></div>
                <div class="summary-row"><span class="muted">Batchại ngoại lệ</span><span>${TXN_EXCEPTION[t.type]}</span></div>
                <div class="summary-row"><span class="muted">Số tiền nhận</span><strong>${money(t.amount)}</strong></div>
                <div class="summary-row"><span class="muted">Tổng đơn</span><span>${money(t.orderTotal)}</span></div>
                <div class="summary-row"><span class="muted">Thời điểm nhận</span><span>${fmtDateTime(t.at)}</span></div>
                ${t.handled ? `<div class="summary-row"><span class="muted">Đã xử lý</span><span>${esc(t.handled.by)} · ${fmtDateTime(t.handled.at)}</span></div>` : ''}
            </div>`;
        $('#excNote').value = t.handled ? t.handled.note : '';
        $('#excNote').readOnly = !!t.handled;
        $('#excSave').hidden = !!t.handled;
        openModal('excModal');
    });

    $('#excForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const note = $('#excNote').value.trim();
        if (note.length < 5) { toast('Ghi cách đã xử lý (ít nhất 5 ký tự)', 'error'); return; }
        const list = getTxns();
        const t = list.find((x) => x.ref === current);
        closeModalFrom($('#excForm'));
        if (!t || t.handled) { toast('Giao dịch đã được xử lý', 'warning'); render(); return; }
        t.handled = { by: 'Chủ cửa hàng', at: new Date().toISOString(), note };
        saveJson(ORD_TXN_KEY, list);
        toast(`Đã đánh dấu xử lý giao dịch ${t.ref}`, 'success');
        render();
    });

    $('#excType').addEventListener('change', render);
    $('#excState').addEventListener('change', render);
    render();
}

/* =====================================================================
   ADMIN: CẤU HÌNH BÁN HÀNG
   ===================================================================== */
// Giới hạn lấy từ min_value / max_value trong seed app_settings.
const SETTING_RULES = {
    order_hold_minutes: { min: 5, max: 1440, label: 'Thời gian giữ đơn chờ thanh toán' },
    auto_complete_after_hours: { min: 1, max: 720, label: 'Tự hoàn tất đơn sau khi giao' },
    free_ship_threshold: { min: 0, max: null, label: 'Ngưỡng miễn phí giao hàng' },
    max_orders_per_slot: { min: 1, max: 1000, label: 'Số đơn tối đa mỗi khung giờ' }
};

function initOrdAdminSettings() {
    const fields = ['store_open_time', 'store_close_time', ...Object.keys(SETTING_RULES)];

    function renderState() {
        const st = storeState();
        $('#storeState').innerHTML = st.open
            ? `<div class="notice notice-info">Cửa hàng đang mở cửa (${st.openAt} - ${st.closeAt}). Khách đặt được đơn.</div>`
            : `<div class="notice notice-warning">Cửa hàng đang đóng cửa (${st.openAt} - ${st.closeAt}). Khách chỉ sửa được giỏ hàng, chưa đặt được đơn.</div>`;
    }

    function fill(values) {
        fields.forEach((k) => { $('#set_' + k).value = values[k]; });
        renderState();
    }

    $('#settingsForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const v = { store_open_time: $('#set_store_open_time').value, store_close_time: $('#set_store_close_time').value };
        const errors = [];
        if (!v.store_open_time || !v.store_close_time) errors.push('Nhập đủ giờ mở cửa và giờ đóng cửa.');
        else if (v.store_open_time >= v.store_close_time) errors.push('Giờ mở cửa phải trước giờ đóng cửa.');
        Object.entries(SETTING_RULES).forEach(([k, r]) => {
            const raw = $('#set_' + k).value;
            const n = Number(raw);
            if (raw === '' || !Number.isInteger(n) || n < r.min || (r.max != null && n > r.max)) {
                errors.push(`${r.label}: nhập số nguyên từ ${r.min}${r.max != null ? ' đến ' + r.max : ' trở lên'}.`);
            }
            v[k] = n;
        });
        if (errors.length) {
            $('#settingsErrors').innerHTML = `<div class="notice notice-danger">${errors.map(esc).join('<br>')}</div>`;
            toast('Cấu hình chưa hợp lệ', 'error');
            return;
        }
        $('#settingsErrors').innerHTML = '';
        saveJson(ORD_SETTINGS_KEY, v);
        renderState();
        toast('Đã lưu cấu hình bán hàng', 'success');
    });

    $('#settingsReset').addEventListener('click', () => {
        fill(DEFAULT_SETTINGS);
        toast('Đã điền lại giá trị mặc định. Bấm Lưu để áp dụng.', 'warning');
    });

    fill(getSettings());
}

/* ---------------- Khởi chạy theo trang ---------------- */
document.addEventListener('DOMContentLoaded', async () => {
    await productsReady;
    const routes = {
        // Luồng chung: <body data-page="ord-..."> -> init tương ứng -> đọc localStorage -> render -> thao tác thì lưu rồi render lại.
        'ord-pay-result': initOrdPayResult,
        'ord-admin-pay-exceptions': initOrdAdminPayExceptions,
        'ord-admin-settings': initOrdAdminSettings
    };
    routes[document.body.dataset.page]?.();
});
