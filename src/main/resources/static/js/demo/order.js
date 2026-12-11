'use strict';

/* =====================================================================
   FreshFruit - order.js (Long)
   Giỏ hàng, đặt hàng, thanh toán, duyệt đơn, ngoại lệ thanh toán, cấu hình bán hàng.
   Dữ liệu MOCK trong localStorage, chưa gọi API.
   Dùng lại tiện ích và dữ liệu mẫu của app.js ($, money, esc, toast, PRODUCTS, getCart...).
   Mỗi trang khai báo <body data-page="ord-..."> và chỉ chạy phần init của mình.
   ===================================================================== */

/* ---------------- Hằng số, theo DB crms_swp ---------------- */
const ORD_KEY = 'ff_ord_orders';
const ORD_SETTINGS_KEY = 'ff_ord_settings';
const ORD_ADDR_KEY = 'ff_ord_addresses';
const ORD_TXN_KEY = 'ff_ord_txns';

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
const PAY_METHOD = { cod: 'Thanh toán khi nhận hàng (COD)', online: 'Thanh toán online (VNPay)' };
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
const SHIP_FEE = 25000;
const POINTS_BALANCE = 120;
const POINT_VALUE = 1000;
const POINTS_MAX_PCT = 20;
const HANOI_ZONES = ['Ba Đình', 'Hoàn Kiếm', 'Hai Bà Trưng', 'Đống Đa', 'Cầu Giấy', 'Thanh Xuân', 'Tây Hồ', 'Hoàng Mai', 'Long Biên', 'Hà Đông'];
const SLOTS = [
    { id: 1, start: '08:00', end: '10:00' },
    { id: 2, start: '10:00', end: '12:00' },
    { id: 3, start: '14:00', end: '16:00' },
    { id: 4, start: '16:00', end: '18:00' },
    { id: 5, start: '18:00', end: '20:00' }
];
// shortcut: số đơn đã chiếm khung giờ là số giả, thay bằng v_slot_usage khi có API.
const SLOT_USED = { today: { 1: 20, 2: 12, 3: 5, 4: 19, 5: 3 }, other: { 1: 6, 2: 4, 3: 2, 4: 8, 5: 1 } };
const CANCEL_REASONS = ['Tôi đổi ý, không muốn mua nữa', 'Tôi đặt nhầm sản phẩm hoặc số lượng', 'Tôi muốn đổi địa chỉ hoặc thời gian giao', 'Lý do khác'];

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
const minutesFromNow = (m) => new Date(Date.now() + m * 60000).toISOString();
const hoursAgo = (h) => minutesFromNow(-h * 60);
const fmtDateTime = (d) => new Date(d).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
const fmtTime = (d) => new Date(d).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
// Ngày theo giờ máy người dùng (todayISO của app.js dùng UTC, lệch ngày sau 0h ở Việt Nam).
const localISO = (d = new Date()) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const queryParam = (name) => new URLSearchParams(location.search).get(name);
const slotLabel = (id) => {
    const s = SLOTS.find((x) => x.id === Number(id));
    return s ? `${s.start} - ${s.end}` : 'Không chọn khung giờ';
};

const getSettings = () => ({ ...DEFAULT_SETTINGS, ...loadJson(ORD_SETTINGS_KEY, {}) });

function storeState(now = new Date()) {
    const s = getSettings();
    const hm = now.toTimeString().slice(0, 5);
    return { open: hm >= s.store_open_time && hm < s.store_close_time, openAt: s.store_open_time, closeAt: s.store_close_time };
}

function storeNoticeHtml() {
    const st = storeState();
    if (st.open) return '';
    return `<div class="notice notice-warning">Cửa hàng đã đóng cửa (mở từ ${st.openAt} đến ${st.closeAt}).
        Bạn vẫn sửa được giỏ hàng, nhưng chỉ đặt được đơn khi cửa hàng mở cửa lại.</div>`;
}

/* ---------------- Dữ liệu đơn hàng mock ---------------- */
function mkOrder(o) {
    const history = [];
    let at = new Date(o.createdAt).getTime();
    o.path.forEach((to, i) => {
        history.push({
            from: i ? o.path[i - 1] : null, to, at: new Date(at).toISOString(),
            by: o.by?.[i] || (i ? 'Cửa hàng' : o.customer),
            reason: i === o.path.length - 1 ? o.reason || null : null
        });
        at += 45 * 60000;
    });
    return {
        code: o.code, customer: o.customer, phone: o.phone, address: o.address, zone: o.zone,
        createdAt: o.createdAt, deliveryDate: o.deliveryDate, slotId: o.slotId,
        payMethod: o.payMethod, payStatus: o.payStatus, dueAt: o.dueAt || null,
        status: o.path[o.path.length - 1], statusReason: o.reason || null,
        items: o.items, shipFee: o.shipFee ?? 0, voucherCode: o.voucherCode || null,
        voucherDiscount: o.voucherDiscount || 0, pointsUsed: o.pointsUsed || 0, pointsDiscount: (o.pointsUsed || 0) * POINT_VALUE,
        history
    };
}

function seedOrders() {
    const me = CURRENT_CUSTOMER;
    const phone = '0912 345 678';
    const addr = '12 Phố Huế, Hai Bà Trưng, Hà Nội';
    const today = localISO();
    return [
        mkOrder({ code: 'FF261210-004', customer: me, phone, address: addr, zone: 'Hai Bà Trưng', createdAt: minutesFromNow(-8), deliveryDate: today, slotId: 3,
            payMethod: 'online', payStatus: 'unpaid', dueAt: minutesFromNow(22), path: ['pending_payment'],
            items: [{ productId: 4, qty: 1, price: 120000 }, { productId: 1, qty: 2, price: 45000 }], shipFee: 25000 }),
        mkOrder({ code: 'FF261210-003', customer: 'Long Trần', phone: '0903 111 222', address: '45 Trần Duy Hưng, Cầu Giấy, Hà Nội', zone: 'Cầu Giấy', createdAt: hoursAgo(1), deliveryDate: today, slotId: 4,
            payMethod: 'online', payStatus: 'paid', path: ['pending_payment', 'pending_confirm'], by: ['Long Trần', 'VNPay (IPN)'],
            items: [{ productId: 6, qty: 1, price: 180000 }, { productId: 8, qty: 2, price: 78000 }], shipFee: 0, voucherCode: 'FRESH10', voucherDiscount: 33600 }),
        mkOrder({ code: 'FF261210-002', customer: me, phone, address: addr, zone: 'Hai Bà Trưng', createdAt: hoursAgo(2), deliveryDate: today, slotId: 5,
            payMethod: 'cod', payStatus: 'unpaid', path: ['pending_confirm'],
            items: [{ productId: 2, qty: 3, price: 32000 }, { productId: 11, qty: 1, price: 25000 }], shipFee: 25000, pointsUsed: 20 }),
        mkOrder({ code: 'FF261210-001', customer: 'Hiếu Phạm', phone: '0987 654 321', address: '8 Nguyễn Trãi, Thanh Xuân, Hà Nội', zone: 'Thanh Xuân', createdAt: hoursAgo(3), deliveryDate: today, slotId: 3,
            payMethod: 'cod', payStatus: 'unpaid', path: ['pending_confirm'],
            items: [{ productId: 7, qty: 4, price: 18000 }], shipFee: 25000 }),
        mkOrder({ code: 'FF261209-017', customer: me, phone, address: addr, zone: 'Hai Bà Trưng', createdAt: hoursAgo(20), deliveryDate: today, slotId: 2,
            payMethod: 'cod', payStatus: 'unpaid', path: ['pending_confirm', 'confirmed', 'picking', 'shipped_out', 'delivering'],
            by: [me, 'Chủ cửa hàng', 'Kho', 'Kho', 'Nhân viên giao hàng'],
            items: [{ productId: 10, qty: 1, price: 130000 }, { productId: 3, qty: 2, price: 22000 }], shipFee: 25000 }),
        mkOrder({ code: 'FF261209-012', customer: me, phone, address: addr, zone: 'Hai Bà Trưng', createdAt: hoursAgo(26), deliveryDate: today, slotId: 1,
            payMethod: 'online', payStatus: 'paid', path: ['pending_payment', 'pending_confirm', 'confirmed', 'picking', 'shipped_out', 'delivering', 'delivered'],
            by: [me, 'VNPay (IPN)', 'Chủ cửa hàng', 'Kho', 'Kho', 'Nhân viên giao hàng', 'Nhân viên giao hàng'],
            items: [{ productId: 13, qty: 1, price: 350000 }], shipFee: 0 }),
        mkOrder({ code: 'FF261207-021', customer: me, phone, address: addr, zone: 'Hai Bà Trưng', createdAt: hoursAgo(80), deliveryDate: '2026-12-07', slotId: 3,
            payMethod: 'cod', payStatus: 'paid', path: ['pending_confirm', 'confirmed', 'picking', 'shipped_out', 'delivering', 'delivered', 'completed'],
            by: [me, 'Chủ cửa hàng', 'Kho', 'Kho', 'Nhân viên giao hàng', 'Nhân viên giao hàng', me],
            items: [{ productId: 9, qty: 2, price: 95000 }, { productId: 11, qty: 2, price: 25000 }], shipFee: 25000 }),
        mkOrder({ code: 'FF261206-008', customer: me, phone, address: addr, zone: 'Hai Bà Trưng', createdAt: hoursAgo(100), deliveryDate: '2026-12-06', slotId: 4,
            payMethod: 'cod', payStatus: 'unpaid', path: ['pending_confirm', 'rejected'], by: [me, 'Chủ cửa hàng'],
            reason: 'Hết dâu tây Đà Lạt đạt chuẩn trong ngày giao bạn chọn.',
            items: [{ productId: 4, qty: 3, price: 120000 }], shipFee: 0 }),
        mkOrder({ code: 'FF261205-030', customer: 'Tấn Lê', phone: '0977 888 999', address: '77 Láng Hạ, Đống Đa, Hà Nội', zone: 'Đống Đa', createdAt: hoursAgo(120), deliveryDate: '2026-12-05', slotId: 2,
            payMethod: 'online', payStatus: 'expired', dueAt: hoursAgo(119.5), path: ['pending_payment', 'cancelled'], by: ['Tấn Lê', 'Hệ thống'],
            reason: 'Quá hạn thanh toán.', items: [{ productId: 12, qty: 1, price: 220000 }], shipFee: 25000 })
    ];
}

function seedTxns() {
    return [
        { ref: 'VNP14082231', orderCode: 'FF261205-030', type: 'paid_after_cancel', amount: 245000, orderTotal: 245000, at: hoursAgo(119), handled: null },
        { ref: 'VNP14082760', orderCode: 'FF261209-033', type: 'amount_mismatch', amount: 150000, orderTotal: 175000, at: hoursAgo(18), handled: null },
        { ref: 'VNP14083102', orderCode: 'FF261209-040', type: 'late_payment', amount: 98000, orderTotal: 98000, at: hoursAgo(9), handled: null },
        { ref: 'VNP14079914', orderCode: 'FF261204-011', type: 'late_payment', amount: 312000, orderTotal: 312000, at: hoursAgo(140),
            handled: { by: 'Chủ cửa hàng', at: hoursAgo(138), note: 'Đã gọi khách, khách đồng ý đặt lại đơn mới. Hoàn tiền thủ công qua chuyển khoản.' } }
    ];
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

function updateOrder(code, fn) {
    const orders = getOrders();
    const o = orders.find((x) => x.code === code);
    if (!o) return null;
    fn(o);
    saveJson(ORD_KEY, orders);
    return o;
}

function orderTotals(o) {
    const subtotal = o.items.reduce((s, i) => s + i.qty * i.price, 0);
    return { subtotal, total: Math.max(0, subtotal + o.shipFee - o.voucherDiscount - o.pointsDiscount) };
}

// Thanh toán dạng chữ ngắn: COD chưa trả là bình thường, không cần badge.
const payText = (o) => {
    if (o.payMethod === 'cod') return o.payStatus === 'paid' ? 'COD, đã thu tiền' : 'Thanh toán khi nhận hàng';
    return `VNPay, ${PAY_STATUS[o.payStatus]?.label.toLowerCase() || o.payStatus}`;
};
const itemName = (i) => productById(i.productId)?.name || `Sản phẩm #${i.productId}`;
const canPayNow = (o) => o.status === 'pending_payment' && o.dueAt && new Date(o.dueAt) > new Date();
const canCancel = (o) => o.status === 'pending_payment' || o.status === 'pending_confirm';

function summaryHtml(o) {
    const t = orderTotals(o);
    return `
    <div class="summary-list">
        <div class="summary-row"><span>Tạm tính</span><strong>${money(t.subtotal)}</strong></div>
        <div class="summary-row"><span>Phí giao hàng</span><strong>${o.shipFee ? money(o.shipFee) : 'Miễn phí'}</strong></div>
        ${o.voucherDiscount ? `<div class="summary-row"><span>Voucher ${esc(o.voucherCode)}</span><strong class="text-success">-${money(o.voucherDiscount)}</strong></div>` : ''}
        ${o.pointsDiscount ? `<div class="summary-row"><span>Dùng ${o.pointsUsed} điểm</span><strong class="text-success">-${money(o.pointsDiscount)}</strong></div>` : ''}
        <div class="summary-row total"><span>Tổng thanh toán</span><span>${money(t.total)}</span></div>
    </div>`;
}

function itemsTableHtml(o) {
    const rows = o.items.map((i) => {
        const p = productById(i.productId);
        return `<tr>
            <td><div class="row row-lg">
                ${p ? `<img class="thumb-sm" src="${productImg(p)}" alt="">` : ''}
                <strong>${esc(itemName(i))}</strong></div></td>
            <td>${money(i.price)}</td><td>${i.qty}</td><td><strong>${money(i.price * i.qty)}</strong></td>
        </tr>`;
    }).join('');
    return `<div class="table-wrap"><table class="data-table">
        <thead><tr><th>Sản phẩm</th><th>Đơn giá</th><th>Số lượng</th><th>Thành tiền</th></tr></thead>
        <tbody>${rows}</tbody></table></div>`;
}

function timelineHtml(o) {
    const items = [...o.history].reverse().map((h) => `
        <li><strong>${esc(STATUS[h.to]?.label || h.to)}</strong>
            <span class="when">${fmtDateTime(h.at)} · ${esc(h.by || 'Hệ thống')}</span>
            ${h.reason ? `<div class="small">Lý do: ${esc(h.reason)}</div>` : ''}</li>`).join('');
    return `<ul class="timeline">${items}</ul>`;
}

function deliveryInfoHtml(o) {
    return `
    <div class="summary-list">
        <div class="summary-row"><span class="muted">Người nhận</span><strong>${esc(o.customer)} · ${esc(o.phone)}</strong></div>
        <div class="summary-row"><span class="muted">Địa chỉ</span><span class="ta-right">${esc(o.address)}</span></div>
        <div class="summary-row"><span class="muted">Ngày giao</span><span>${fmtDate(o.deliveryDate)} · ${slotLabel(o.slotId)}</span></div>
        <div class="summary-row"><span class="muted">Thanh toán</span><span class="ta-right">${PAY_METHOD[o.payMethod]}<br>${payBadge(o.payStatus)}</span></div>
    </div>`;
}

const notFoundHtml = (text, href, label) => `<div class="card empty-state">${esc(text)}
    <div class="mt-16"><a href="${href}" class="btn btn-primary">${label}</a></div></div>`;

/* =====================================================================
   GIỎ HÀNG
   ===================================================================== */
function initOrdCart() {
    $('#storeNotice').innerHTML = storeNoticeHtml();

    // Mỗi dòng giỏ giữ giá lúc thêm (unit_price_when_added) để báo khi giá đổi.
    function syncLines() {
        const cart = getCart();
        let changed = false;
        cart.forEach((l) => {
            const p = productById(l.id);
            if (p && l.addedPrice == null) { l.addedPrice = p.price; changed = true; }
        });
        if (changed) saveCart(cart);
        return cart;
    }

    function render() {
        const cart = syncLines();
        const s = getSettings();
        let subtotal = 0;
        let stopped = 0;
        let priceChanged = 0;

        $('#cartBody').innerHTML = cart.map((l) => {
            const p = productById(l.id);
            if (!p) return '';
            const isStopped = p.status !== 'active';
            const changed = !isStopped && l.addedPrice !== p.price;
            if (isStopped) stopped++; else subtotal += p.price * l.qty;
            if (changed) priceChanged++;
            const note = isStopped
                ? '<div class="small text-danger">Sản phẩm đã ngừng bán, hãy xóa khỏi giỏ.</div>'
                : changed ? `<div class="small text-danger">Giá đã đổi từ ${money(l.addedPrice)} thành ${money(p.price)}.</div>` : '';
            return `
            <tr>
                <td><div class="row row-lg">
                    <img class="thumb-sm" src="${productImg(p)}" alt="">
                    <div><strong>${esc(p.name)}</strong><div class="small muted">${money(p.price)} / ${esc(p.unit)}</div>${note}</div>
                </div></td>
                <td>${money(p.price)}</td>
                <td><div class="qty-input">
                    <button type="button" data-dec="${p.id}" aria-label="Giảm số lượng ${esc(p.name)}">−</button>
                    <input value="${l.qty}" readonly aria-label="Số lượng ${esc(p.name)}">
                    <button type="button" data-inc="${p.id}" aria-label="Tăng số lượng ${esc(p.name)}">+</button>
                </div></td>
                <td><strong>${isStopped ? '-' : money(p.price * l.qty)}</strong></td>
                <td><button class="btn btn-ghost btn-sm text-danger" type="button" data-remove="${p.id}">Xóa</button></td>
            </tr>`;
        }).join('');

        const empty = cart.length === 0;
        $('#cartTableWrap').hidden = empty;
        $('#cartEmpty').hidden = !empty;

        const shipping = subtotal === 0 || subtotal >= s.free_ship_threshold ? 0 : SHIP_FEE;
        $('#sumSubtotal').textContent = money(subtotal);
        $('#sumShipping').textContent = subtotal > 0 && shipping === 0 ? 'Miễn phí' : money(shipping);
        $('#sumTotal').textContent = money(subtotal + shipping);
        $('#freeShipHint').textContent = subtotal > 0 && subtotal < s.free_ship_threshold
            ? `Mua thêm ${money(s.free_ship_threshold - subtotal)} để được miễn phí giao hàng.`
            : `Miễn phí giao hàng cho đơn từ ${money(s.free_ship_threshold)}.`;

        const warn = [];
        if (stopped) warn.push(`${stopped} sản phẩm đã ngừng bán. Xóa khỏi giỏ để tiếp tục.`);
        if (priceChanged) warn.push(`${priceChanged} sản phẩm đã đổi giá. Giá mới được dùng khi đặt hàng.`);
        $('#cartWarnings').innerHTML = warn.length ? `<div class="notice notice-warning">${warn.map(esc).join('<br>')}</div>` : '';
        $('#acceptPrices').hidden = priceChanged === 0;

        const st = storeState();
        $('#goCheckout').disabled = empty || stopped > 0 || !st.open;
        $('#checkoutHint').textContent = !st.open ? `Đặt hàng được từ ${st.openAt} đến ${st.closeAt}.`
            : stopped ? 'Xóa sản phẩm ngừng bán để thanh toán.' : '';
    }

    function changeQty(id, delta) {
        const cart = getCart();
        const line = cart.find((l) => l.id === id);
        if (!line) return;
        line.qty = Math.max(1, Math.min(99, line.qty + delta));
        saveCart(cart);
        render();
    }

    $('#cartBody').addEventListener('click', (e) => {
        const inc = e.target.closest('[data-inc]');
        const dec = e.target.closest('[data-dec]');
        const rm = e.target.closest('[data-remove]');
        if (inc) changeQty(Number(inc.dataset.inc), 1);
        if (dec) changeQty(Number(dec.dataset.dec), -1);
        if (rm) {
            const id = Number(rm.dataset.remove);
            openConfirm(`Xóa ${productById(id)?.name || 'sản phẩm'} khỏi giỏ hàng?`, () => {
                saveCart(getCart().filter((l) => l.id !== id));
                toast('Đã xóa sản phẩm khỏi giỏ', 'success');
                render();
            });
        }
    });

    $('#acceptPrices').addEventListener('click', () => {
        const cart = getCart();
        cart.forEach((l) => { const p = productById(l.id); if (p) l.addedPrice = p.price; });
        saveCart(cart);
        toast('Đã cập nhật giá mới cho giỏ hàng', 'success');
        render();
    });

    $('#goCheckout').addEventListener('click', () => { location.href = '/thanh-toan'; });

    render();
}

/* =====================================================================
   THANH TOÁN (đặt đơn)
   ===================================================================== */
function getAddresses() {
    const list = loadJson(ORD_ADDR_KEY, null);
    if (Array.isArray(list)) return list;
    // shortcut: sổ địa chỉ mock, thay bằng dữ liệu addresses của Hiếu.
    const seed = [
        { id: 1, name: CURRENT_CUSTOMER, phone: '0912 345 678', line: '12 Phố Huế', zone: 'Hai Bà Trưng', isDefault: true },
        { id: 2, name: CURRENT_CUSTOMER, phone: '0912 345 678', line: 'Tầng 5, 18 Tam Trinh', zone: 'Hoàng Mai', isDefault: false }
    ];
    saveJson(ORD_ADDR_KEY, seed);
    return seed;
}

function initOrdCheckout() {
    const s = getSettings();
    let voucher = null;
    let submitting = false;

    const lines = () => getCart().map((l) => ({ ...l, p: productById(l.id) })).filter((l) => l.p);
    const valid = () => lines().filter((l) => l.p.status === 'active');

    function renderAddresses(selectId) {
        const list = getAddresses();
        const chosen = selectId ?? (list.find((a) => a.isDefault) || list[0])?.id;
        $('#addrList').innerHTML = list.length ? list.map((a) => `
            <label class="pay-option">
                <input type="radio" name="addr" value="${a.id}" ${a.id === chosen ? 'checked' : ''}>
                <span><strong>${esc(a.name)} · ${esc(a.phone)}</strong>${a.isDefault ? ' <span class="badge badge-info">Mặc định</span>' : ''}<br>
                <small class="muted">${esc(a.line)}, ${esc(a.zone)}, Hà Nội</small></span>
            </label>`).join('') : '<p class="muted">Bạn chưa có địa chỉ. Thêm địa chỉ để đặt hàng.</p>';
    }

    function renderDates() {
        $('#ckDate').innerHTML = [0, 1, 2].map((d) => {
            const dt = new Date(Date.now() + d * 86400000);
            const iso = localISO(dt);
            const label = ['Hôm nay', 'Ngày mai', 'Ngày kia'][d];
            return `<option value="${iso}">${label}, ${fmtDate(dt)}</option>`;
        }).join('');
    }

    function renderSlots() {
        const isToday = $('#ckDate').value === localISO();
        const used = isToday ? SLOT_USED.today : SLOT_USED.other;
        const nowHm = new Date().toTimeString().slice(0, 5);
        const prev = $('input[name="slot"]:checked')?.value;
        $('#slotList').innerHTML = SLOTS.map((sl) => {
            const left = s.max_orders_per_slot - (used[sl.id] || 0);
            const passed = isToday && sl.start <= nowHm;
            const disabled = passed || left <= 0;
            const note = passed ? 'Đã qua giờ đặt' : left <= 0 ? 'Đã đủ đơn' : `Còn ${left} chỗ`;
            return `<label class="pay-option ${disabled ? 'is-disabled' : ''}">
                <input type="radio" name="slot" value="${sl.id}" ${disabled ? 'disabled' : ''} ${!disabled && String(sl.id) === prev ? 'checked' : ''}>
                <span><strong>${sl.start} - ${sl.end}</strong><br><small class="muted">${note}</small></span>
            </label>`;
        }).join('');
    }

    function totals() {
        const subtotal = valid().reduce((sum, l) => sum + l.p.price * l.qty, 0);
        const shipFee = subtotal === 0 || subtotal >= s.free_ship_threshold ? 0 : SHIP_FEE;
        const voucherDiscount = voucher && subtotal >= voucher.min ? Math.round(subtotal * voucher.percent / 100) : 0;
        const maxPoints = Math.min(POINTS_BALANCE, Math.floor((subtotal * POINTS_MAX_PCT / 100) / POINT_VALUE));
        const pointsUsed = Math.max(0, Math.min(maxPoints, Math.floor(Number($('#ckPoints').value) || 0)));
        const pointsDiscount = pointsUsed * POINT_VALUE;
        return { subtotal, shipFee, voucherDiscount, maxPoints, pointsUsed, pointsDiscount,
            total: Math.max(0, subtotal + shipFee - voucherDiscount - pointsDiscount) };
    }

    function renderSummary() {
        const ls = lines();
        $('#ckItems').innerHTML = ls.length ? ls.map((l) => `
            <div class="summary-row"><span>${esc(l.p.name)} x ${l.qty}${l.p.status !== 'active' ? ' <span class="badge badge-danger">Ngừng bán</span>' : ''}</span>
            <strong>${money(l.p.price * l.qty)}</strong></div>`).join('') : '<p class="muted">Giỏ hàng đang trống.</p>';
        const t = totals();
        $('#ckSubtotal').textContent = money(t.subtotal);
        $('#ckShipping').textContent = t.subtotal > 0 && t.shipFee === 0 ? 'Miễn phí' : money(t.shipFee);
        $('#ckVoucher').textContent = '-' + money(t.voucherDiscount);
        $('#ckPointsValue').textContent = '-' + money(t.pointsDiscount);
        $('#ckTotal').textContent = money(t.total);
        $('#ckPointsHint').textContent = `Bạn có ${POINTS_BALANCE} điểm, dùng tối đa ${t.maxPoints} điểm cho đơn này (1 điểm = ${money(POINT_VALUE)}).`;
        $('#ckPoints').max = t.maxPoints;

        const stopped = ls.some((l) => l.p.status !== 'active');
        const priceChanged = ls.some((l) => l.addedPrice != null && l.addedPrice !== l.p.price);
        const warn = [];
        if (stopped) warn.push('Giỏ có sản phẩm ngừng bán. Quay lại giỏ hàng để xóa.');
        if (priceChanged) warn.push('Một số sản phẩm đã đổi giá. Tổng tiền đã tính theo giá mới.');
        $('#ckWarnings').innerHTML = warn.length ? `<div class="notice notice-warning">${warn.map(esc).join('<br>')}</div>` : '';

        $('#ckStoreNotice').innerHTML = storeNoticeHtml();
        $('#placeOrder').disabled = !storeState().open || stopped || ls.length === 0;
    }

    $('#ckDate').addEventListener('change', renderSlots);
    $('#ckPoints').addEventListener('input', renderSummary);

    $('#voucherApply').addEventListener('click', () => {
        const code = $('#voucherInput').value.trim().toUpperCase();
        if (!code) { toast('Nhập mã giảm giá', 'warning'); return; }
        // shortcut: kiểm voucher bằng danh sách mock của app.js, thay bằng hàm của Khánh.
        const v = VOUCHERS.find((x) => x.code === code && x.status === 'active');
        if (!v) { toast('Mã giảm giá không hợp lệ hoặc đã hết hạn', 'error'); return; }
        if (totals().subtotal < v.min) { toast(`Đơn cần tối thiểu ${money(v.min)} để dùng mã này`, 'error'); return; }
        voucher = v;
        $('#voucherMsg').hidden = false;
        $('#voucherMsg').textContent = `Đã áp dụng ${v.code}: giảm ${v.percent}%.`;
        $('#voucherRemove').hidden = false;
        toast(`Đã áp dụng mã ${v.code}`, 'success');
        renderSummary();
    });

    $('#voucherRemove').addEventListener('click', () => {
        voucher = null;
        $('#voucherInput').value = '';
        $('#voucherMsg').hidden = true;
        $('#voucherRemove').hidden = true;
        renderSummary();
    });

    // Thêm địa chỉ, chỉ khu vực Hà Nội.
    $('#addrZone').innerHTML = HANOI_ZONES.map((z) => `<option>${esc(z)}</option>`).join('');
    $('#addAddress').addEventListener('click', () => {
        $('#addrForm').reset();
        $('#addrName').value = CURRENT_CUSTOMER;
        openModal('addrModal');
    });
    $('#addrForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const name = $('#addrName').value.trim();
        const phone = $('#addrPhone').value.trim();
        const line = $('#addrLine').value.trim();
        if (!name || !line) { toast('Nhập đủ họ tên và địa chỉ', 'error'); return; }
        if (!/^0\d{9}$/.test(phone.replace(/\s/g, ''))) { toast('Số điện thoại gồm 10 số, bắt đầu bằng 0', 'error'); return; }
        const list = getAddresses();
        const makeDefault = $('#addrDefault').checked || list.length === 0;
        if (makeDefault) list.forEach((a) => { a.isDefault = false; });
        const id = Math.max(0, ...list.map((a) => a.id)) + 1;
        list.push({ id, name, phone, line, zone: $('#addrZone').value, isDefault: makeDefault });
        saveJson(ORD_ADDR_KEY, list);
        closeModalFrom($('#addrForm'));
        renderAddresses(id);
        toast('Đã thêm địa chỉ', 'success');
    });

    $('#checkoutForm').addEventListener('submit', (e) => {
        e.preventDefault();
        if (submitting) return;
        if (!storeState().open) { toast('Cửa hàng đã đóng cửa, chưa đặt được đơn', 'error'); renderSummary(); return; }
        const addr = getAddresses().find((a) => a.id === Number($('input[name="addr"]:checked')?.value));
        const slotId = Number($('input[name="slot"]:checked')?.value);
        const pay = $('input[name="pay"]:checked')?.value;
        if (!addr) { toast('Chọn địa chỉ giao hàng', 'error'); return; }
        if (!slotId) { toast('Chọn khung giờ giao hàng', 'error'); return; }
        if (valid().length === 0) { toast('Giỏ hàng đang trống', 'error'); return; }

        submitting = true;
        $('#placeOrder').disabled = true;
        $('#placeOrder').textContent = 'Đang đặt hàng...';

        const t = totals();
        const now = new Date();
        const code = `FF${localISO(now).slice(2).replace(/-/g, '')}-${Math.floor(Math.random() * 900) + 100}`;
        const order = mkOrder({
            code, customer: addr.name, phone: addr.phone, address: `${addr.line}, ${addr.zone}, Hà Nội`, zone: addr.zone,
            createdAt: now.toISOString(), deliveryDate: $('#ckDate').value, slotId,
            payMethod: pay, payStatus: 'unpaid', dueAt: pay === 'online' ? minutesFromNow(s.order_hold_minutes) : null,
            path: [pay === 'online' ? 'pending_payment' : 'pending_confirm'], by: [addr.name],
            items: valid().map((l) => ({ productId: l.p.id, qty: l.qty, price: l.p.price })),
            shipFee: t.shipFee, voucherCode: t.voucherDiscount ? voucher.code : null, voucherDiscount: t.voucherDiscount, pointsUsed: t.pointsUsed
        });

        const orders = getOrders();
        orders.unshift(order);
        saveJson(ORD_KEY, orders);
        saveCart([]);
        location.href = `/dat-hang/thanh-cong?ma=${encodeURIComponent(code)}`;
    });

    renderAddresses();
    renderDates();
    renderSlots();
    renderSummary();
}

/* =====================================================================
   ĐẶT HÀNG THÀNH CÔNG + CỔNG THANH TOÁN GIẢ LẬP
   ===================================================================== */
function initOrdPlaced() {
    const code = queryParam('ma');
    const root = $('#placedRoot');
    let timer = null;

    function render() {
        const o = code && findOrder(code);
        if (!o) {
            root.innerHTML = notFoundHtml('Không tìm thấy đơn hàng.', '/don-hang-cua-toi', 'Xem đơn hàng của tôi');
            return;
        }
        const waiting = canPayNow(o);
        let head;
        if (o.payMethod === 'cod') {
            head = '<div class="notice notice-info">Đặt hàng thành công. Đơn đang chờ cửa hàng xác nhận, bạn trả tiền khi nhận hàng.</div>';
        } else if (waiting) {
            head = `<div class="notice notice-warning">Đơn đang được giữ hàng. Thanh toán trước <strong>${fmtTime(o.dueAt)}</strong>
                (còn <strong id="countdown"></strong>), quá hạn đơn sẽ tự hủy.</div>`;
        } else if (o.payStatus === 'paid') {
            head = '<div class="notice notice-info">Thanh toán thành công. Đơn đang chờ cửa hàng xác nhận.</div>';
        } else {
            head = '<div class="notice notice-danger">Đơn đã quá hạn thanh toán và bị hủy. Bạn có thể đặt lại từ giỏ hàng.</div>';
        }
        root.innerHTML = `
            ${head}
            <div class="checkout-grid">
                <section class="card">
                    <div class="card-header"><h3>Đơn ${esc(o.code)}</h3>${statusBadge(o.status)}</div>
                    ${itemsTableHtml(o)}
                    <div class="card-body">${deliveryInfoHtml(o)}</div>
                </section>
                <aside class="card">
                    <div class="card-header"><h3>Thanh toán</h3></div>
                    <div class="card-body">
                        ${summaryHtml(o)}
                        ${waiting ? '<button class="btn btn-primary btn-block mt-16" type="button" id="payNow">Thanh toán qua VNPay</button>' : ''}
                        <a href="/don-hang-cua-toi/${encodeURIComponent(o.code)}" class="btn btn-outline btn-block mt-16">Xem chi tiết đơn</a>
                        <a href="/san-pham" class="btn btn-ghost btn-block mt-16">Tiếp tục mua sắm</a>
                    </div>
                </aside>
            </div>`;

        clearInterval(timer);
        if (!waiting) return;
        const tick = () => {
            const ms = new Date(o.dueAt) - new Date();
            if (ms <= 0) { clearInterval(timer); render(); return; }
            const el = $('#countdown');
            if (el) el.textContent = `${Math.floor(ms / 60000)} phút ${String(Math.floor(ms / 1000) % 60).padStart(2, '0')} giây`;
        };
        tick();
        timer = setInterval(tick, 1000);
        $('#payNow').addEventListener('click', () => {
            $('#gwAmount').textContent = money(orderTotals(o).total);
            $('#gwCode').textContent = o.code;
            openModal('gatewayModal');
        });
    }

    // Cổng giả lập: "thành công" mô phỏng IPN cập nhật đơn; "hủy" không ghi gì (Return URL chỉ đọc).
    $('#gwSuccess').addEventListener('click', () => {
        updateOrder(code, (o) => {
            if (!canPayNow(o)) return;
            o.payStatus = 'paid';
            changeStatus(o, 'pending_confirm', 'VNPay (IPN)');
        });
        location.href = `/thanh-toan/ket-qua?ma=${encodeURIComponent(code)}`;
    });
    $('#gwCancel').addEventListener('click', () => {
        location.href = `/thanh-toan/ket-qua?ma=${encodeURIComponent(code)}`;
    });

    render();
}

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
   ĐƠN HÀNG CỦA TÔI
   ===================================================================== */
function initOrdMyOrders() {
    $('#orderStatusFilter').innerHTML = '<option value="">Mọi trạng thái</option>' +
        Object.entries(STATUS).map(([k, v]) => `<option value="${k}">${v.label}</option>`).join('');

    function render() {
        const q = $('#orderSearch').value.trim().toLowerCase();
        const st = $('#orderStatusFilter').value;
        const list = getOrders()
            .filter((o) => o.customer === CURRENT_CUSTOMER)
            .filter((o) => (!q || o.code.toLowerCase().includes(q)) && (!st || o.status === st))
            .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));

        $('#myOrdersEmpty').hidden = list.length > 0;
        $('#myOrdersList').innerHTML = list.map((o) => {
            const link = encodeURIComponent(o.code);
            const qty = o.items.reduce((n, i) => n + i.qty, 0);
            const thumbs = o.items.slice(0, 3).map((i) => {
                const p = productById(i.productId);
                return p ? `<img class="thumb-sm" src="${productImg(p)}" alt="">` : '';
            }).join('');
            const names = o.items.map((i) => itemName(i)).join(', ');
            return `
            <article class="card order-card">
                <div class="top">
                    <div><strong>${esc(o.code)}</strong> <span class="muted small">· ${fmtDateTime(o.createdAt)}</span></div>
                    ${statusBadge(o.status)}
                </div>
                <div class="lines">
                    <div class="order-thumbs">${thumbs}</div>
                    <div class="items">${esc(names)}<div class="small muted">${qty} sản phẩm</div></div>
                </div>
                <div class="meta">
                    <span>Giao ${fmtDate(o.deliveryDate)}, ${slotLabel(o.slotId)}</span>
                    <span>${payText(o)}</span>
                </div>
                ${canPayNow(o) ? `<div class="notice notice-warning m-0">Thanh toán trước ${fmtTime(o.dueAt)} để giữ đơn.</div>` : ''}
                <div class="divider"></div>
                <div class="top row-middle">
                    <span>Tổng thanh toán <strong class="price">${money(orderTotals(o).total)}</strong></span>
                    <div class="row">
                        ${canPayNow(o) ? `<a class="btn btn-primary btn-sm" href="/dat-hang/thanh-cong?ma=${link}">Thanh toán</a>` : ''}
                        <a class="btn btn-outline btn-sm" href="/don-hang-cua-toi/${link}">Xem chi tiết</a>
                    </div>
                </div>
            </article>`;
        }).join('');
    }

    $('#orderSearch').addEventListener('input', render);
    $('#orderStatusFilter').addEventListener('change', render);
    render();
}

/* =====================================================================
   CHI TIẾT ĐƠN (khách)
   ===================================================================== */
function initOrdDetail() {
    const code = document.body.dataset.orderCode;
    const root = $('#detailRoot');
    $('#cancelReason').innerHTML = CANCEL_REASONS.map((r) => `<option>${esc(r)}</option>`).join('');

    function noticeFor(o) {
        if (canPayNow(o)) return `<div class="notice notice-warning">Đơn chờ thanh toán online. Thanh toán trước ${fmtTime(o.dueAt)}, quá hạn đơn sẽ tự hủy.</div>`;
        if (o.status === 'rejected') return `<div class="notice notice-danger">Cửa hàng từ chối đơn. Lý do: ${esc(o.statusReason)}</div>`;
        if (o.status === 'cancelled') return `<div class="notice notice-danger">Đơn đã hủy.${o.statusReason ? ' Lý do: ' + esc(o.statusReason) : ''}${o.payStatus === 'paid' ? ' Cửa hàng sẽ liên hệ để hoàn tiền.' : ''}</div>`;
        if (o.status === 'delivery_failed') return `<div class="notice notice-danger">Giao hàng không thành công.${o.statusReason ? ' Lý do: ' + esc(o.statusReason) : ''}</div>`;
        if (o.status === 'delivered') return `<div class="notice notice-info">Đơn đã giao. Kiểm tra hàng rồi bấm "Đã nhận được hàng". Sau ${getSettings().auto_complete_after_hours} giờ, đơn sẽ tự hoàn tất.</div>`;
        return '';
    }

    function render() {
        const o = findOrder(code);
        if (!o || o.customer !== CURRENT_CUSTOMER) {
            root.innerHTML = notFoundHtml(`Không tìm thấy đơn hàng ${code}.`, '/don-hang-cua-toi', 'Về danh sách đơn');
            return;
        }
        $('#detailTitle').textContent = `Đơn ${o.code}`;
        $('#detailSub').textContent = `Đặt lúc ${fmtDateTime(o.createdAt)}`;
        const actions = [
            canPayNow(o) ? `<a class="btn btn-primary btn-block" href="/dat-hang/thanh-cong?ma=${encodeURIComponent(o.code)}">Thanh toán ngay</a>` : '',
            o.status === 'delivered' ? '<button class="btn btn-primary btn-block" type="button" id="confirmReceived">Đã nhận được hàng</button>' : '',
            canCancel(o) ? '<button class="btn btn-danger btn-block mt-16" type="button" id="openCancel">Hủy đơn</button>' : ''
        ].join('');

        root.innerHTML = `
            ${noticeFor(o)}
            <div class="checkout-grid">
                <div class="stack">
                    <section class="card">
                        <div class="card-header"><h3>Sản phẩm</h3>${statusBadge(o.status)}</div>
                        ${itemsTableHtml(o)}
                    </section>
                    <section class="card">
                        <div class="card-header"><h3>Lịch sử trạng thái</h3></div>
                        <div class="card-body">${timelineHtml(o)}</div>
                    </section>
                </div>
                <aside class="stack">
                    <section class="card">
                        <div class="card-header"><h3>Giao hàng</h3></div>
                        <div class="card-body">${deliveryInfoHtml(o)}</div>
                    </section>
                    <section class="card">
                        <div class="card-header"><h3>Thanh toán</h3></div>
                        <div class="card-body">${summaryHtml(o)}${actions ? `<div class="mt-16">${actions}</div>` : ''}</div>
                    </section>
                </aside>
            </div>`;

        $('#openCancel')?.addEventListener('click', () => {
            $('#cancelForm').reset();
            openModal('cancelModal');
        });
        $('#confirmReceived')?.addEventListener('click', () => {
            updateOrder(code, (x) => { if (x.status === 'delivered') changeStatus(x, 'completed', CURRENT_CUSTOMER); });
            toast('Cảm ơn bạn. Đơn đã hoàn tất.', 'success');
            render();
        });
    }

    $('#cancelForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const note = $('#cancelNote').value.trim();
        const reason = $('#cancelReason').value + (note ? `: ${note}` : '');
        const o = updateOrder(code, (x) => { if (canCancel(x)) changeStatus(x, 'cancelled', CURRENT_CUSTOMER, reason); });
        closeModalFrom($('#cancelForm'));
        if (o?.status === 'cancelled') toast('Đã hủy đơn hàng', 'success');
        else toast('Đơn đã đổi trạng thái, không hủy được nữa', 'error');
        render();
    });

    render();
}

/* =====================================================================
   ADMIN: DUYỆT ĐƠN
   ===================================================================== */
function initOrdAdminOrders() {
    const PAGE_SIZE = 8;
    let page = 1;
    let current = null;
    // Có ?ma= thì trang là màn chi tiết của đơn đó, không có thì là màn danh sách.
    const viewing = queryParam('ma');

    $('#adminOrderStatus').innerHTML = '<option value="">Mọi trạng thái</option>' +
        Object.entries(STATUS).map(([k, v]) => `<option value="${k}" ${k === 'pending_confirm' ? 'selected' : ''}>${v.label}</option>`).join('');

    function render() {
        const orders = getOrders();
        const count = (s) => orders.filter((o) => o.status === s).length;
        $('#statPendingConfirm').textContent = count('pending_confirm');
        $('#statPendingPayment').textContent = count('pending_payment');
        $('#statConfirmed').textContent = count('confirmed');
        $('#statRejected').textContent = count('rejected');

        const q = $('#adminOrderSearch').value.trim().toLowerCase();
        const st = $('#adminOrderStatus').value;
        const pay = $('#adminOrderPay').value;
        const list = orders
            .filter((o) => !q || o.code.toLowerCase().includes(q) || o.customer.toLowerCase().includes(q))
            .filter((o) => (!st || o.status === st) && (!pay || o.payMethod === pay))
            .sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt));

        const totalPages = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
        page = Math.min(page, totalPages);
        const rows = list.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE);
        $('#adminOrderCount').textContent = `${list.length} đơn`;
        $('#adminOrderTableBody').innerHTML = rows.length ? rows.map((o) => `
            <tr>
                <td><strong>${esc(o.code)}</strong><div class="small muted">${fmtDateTime(o.createdAt)}</div></td>
                <td>${esc(o.customer)}<div class="small muted">${esc(o.zone)}</div></td>
                <td>${fmtDate(o.deliveryDate)}<div class="small muted">${slotLabel(o.slotId)}</div></td>
                <td>${o.payMethod === 'cod' ? 'COD' : 'VNPay'}<div>${payBadge(o.payStatus)}</div></td>
                <td><strong>${money(orderTotals(o).total)}</strong></td>
                <td>${statusBadge(o.status)}</td>
                <td class="cell-actions">
                    <a class="btn btn-outline btn-sm" href="?ma=${encodeURIComponent(o.code)}">Xem</a>
                    ${o.status === 'pending_confirm' ? `
                        <button class="btn btn-primary btn-sm" type="button" data-approve="${esc(o.code)}">Duyệt</button>
                        <button class="btn btn-danger btn-sm" type="button" data-reject="${esc(o.code)}">Từ chối</button>` : ''}
                </td>
            </tr>`).join('') : '<tr><td colspan="7" class="empty-state">Không có đơn phù hợp.</td></tr>';
        renderPagination($('#adminOrderPagination'), page, totalPages, (p) => { page = p; render(); });
        // Sau khi duyệt / từ chối, render() vẽ lại cả màn chi tiết để thấy trạng thái mới.
        if (viewing) openView(viewing);
    }

    function approve(code) {
        const o = updateOrder(code, (x) => { if (x.status === 'pending_confirm') changeStatus(x, 'confirmed', 'Chủ cửa hàng'); });
        if (o?.status === 'confirmed') toast(`Đã duyệt đơn ${code}. Đơn chuyển sang kho để nhặt hàng.`, 'success');
        else toast('Đơn đã đổi trạng thái, không duyệt được', 'error');
        render();
    }

    function openReject(code) {
        current = code;
        $('#rejectForm').reset();
        $('#rejectCode').textContent = code;
        openModal('rejectModal');
    }

    function openView(code) {
        const o = findOrder(code);
        $('#adminOrderList').hidden = true;
        $('#adminOrderDetail').hidden = false;
        if (!o) { $('#adminOrderBody').innerHTML = notFoundHtml('Không tìm thấy đơn này.', '?', 'Về danh sách'); return; }
        $('#adminOrderTitle').textContent = `Đơn ${o.code}`;
        $('#adminOrderBody').innerHTML = `
            ${o.status === 'rejected' ? `<div class="notice notice-danger">Lý do từ chối: ${esc(o.statusReason)}</div>` : ''}
            ${deliveryInfoHtml(o)}
            <div class="mt-16">${itemsTableHtml(o)}</div>
            <div class="mt-16">${summaryHtml(o)}</div>
            <h3 class="mt-24">Lịch sử trạng thái</h3>
            <div class="mt-16">${timelineHtml(o)}</div>`;
        $('#adminOrderActions').innerHTML = '<a class="btn btn-outline" href="?">Về danh sách</a>' + (o.status === 'pending_confirm' ? `
            <button class="btn btn-danger" type="button" data-reject="${esc(o.code)}">Từ chối</button>
            <button class="btn btn-primary" type="button" data-approve="${esc(o.code)}">Duyệt đơn</button>` : '');
    }

    document.addEventListener('click', (e) => {
        const a = e.target.closest('[data-approve]');
        const r = e.target.closest('[data-reject]');
        if (a) approve(a.dataset.approve);
        if (r) openReject(r.dataset.reject);
    });

    $('#rejectForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const reason = $('#rejectReason').value.trim();
        if (reason.length < 5) { toast('Nhập lý do từ chối (ít nhất 5 ký tự)', 'error'); return; }
        const o = updateOrder(current, (x) => { if (x.status === 'pending_confirm') changeStatus(x, 'rejected', 'Chủ cửa hàng', reason); });
        closeModalFrom($('#rejectForm'));
        if (o?.status === 'rejected') toast(`Đã từ chối đơn ${current}. Hàng giữ được nhả, khách nhận thông báo.`, 'success');
        else toast('Đơn đã đổi trạng thái, không từ chối được', 'error');
        render();
    });

    $('#adminOrderSearch').addEventListener('input', () => { page = 1; render(); });
    $('#adminOrderStatus').addEventListener('change', () => { page = 1; render(); });
    $('#adminOrderPay').addEventListener('change', () => { page = 1; render(); });
    render();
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
                <div class="summary-row"><span class="muted">Loại ngoại lệ</span><span>${TXN_EXCEPTION[t.type]}</span></div>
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
document.addEventListener('DOMContentLoaded', () => {
    const routes = {
        // Luồng chung: <body data-page="ord-..."> -> init tương ứng -> đọc localStorage -> render -> thao tác thì lưu rồi render lại.
        'ord-cart': initOrdCart,
        'ord-checkout': initOrdCheckout,
        'ord-placed': initOrdPlaced,
        'ord-pay-result': initOrdPayResult,
        'ord-my-orders': initOrdMyOrders,
        'ord-detail': initOrdDetail,
        'ord-admin-orders': initOrdAdminOrders,
        'ord-admin-pay-exceptions': initOrdAdminPayExceptions,
        'ord-admin-settings': initOrdAdminSettings
    };
    routes[document.body.dataset.page]?.();
});
