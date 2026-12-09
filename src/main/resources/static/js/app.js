'use strict';

/* =====================================================================
   FreshFruit - app.js
   Toàn bộ tương tác giao diện bằng JavaScript thuần, dữ liệu MOCK.
   Không gọi API, không gửi dữ liệu lên server.
   Mỗi trang khai báo <body data-page="..."> và chỉ chạy phần init của mình.
   ===================================================================== */

/* ---------------- Tiện ích chung ---------------- */
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
const money = (n) => new Intl.NumberFormat('vi-VN').format(Math.round(n || 0)) + ' đ';
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmtDate = (d) => new Date(d).toLocaleDateString('vi-VN');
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
function openModal(id) {
    const m = document.getElementById(id);
    if (m) m.classList.add('open');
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
});

document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    $$('.modal-backdrop.open').forEach((m) => m.classList.remove('open'));
    $$('.dropdown.open').forEach((d) => d.classList.remove('open'));
    document.body.classList.remove('nav-open', 'sidebar-open');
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

/* =====================================================================
   DỮ LIỆU MOCK
   ===================================================================== */
const CATEGORIES = [
    { id: 'trai-cay-tuoi', name: 'Trái cây tươi', desc: 'Hoa quả tươi theo mùa, thu hoạch trong ngày' },
    { id: 'trai-cay-nhap-khau', name: 'Trái cây nhập khẩu', desc: 'Trái cây nhập khẩu chọn lọc' },
    { id: 'gio-qua', name: 'Giỏ quà', desc: 'Giỏ quà trái cây biếu tặng' },
    { id: 'nuoc-ep', name: 'Nước ép', desc: 'Nước ép trái cây nguyên chất' },
    { id: 'kho-hoa-qua', name: 'Khô & hạt', desc: 'Hoa quả sấy khô, hạt rang' }
];

const PRODUCTS = [
    { id: 1, name: 'Táo đỏ', cat: 'trai-cay-tuoi', price: 45000, stock: 120, unit: 'kg', image: 'tao.jpg', status: 'active', desc: 'Táo đỏ giòn, ngọt thanh, giàu chất xơ.' },
    { id: 2, name: 'Cam sành', cat: 'trai-cay-tuoi', price: 32000, stock: 80, unit: 'kg', image: 'cam.jpg', status: 'active', desc: 'Cam sành mọng nước, vị chua ngọt tự nhiên.' },
    { id: 3, name: 'Chuối tiêu', cat: 'trai-cay-tuoi', price: 22000, stock: 9, unit: 'kg', image: 'chuoi.jpg', status: 'active', desc: 'Chuối tiêu chín tự nhiên, giàu kali.' },
    { id: 4, name: 'Dâu tây Đà Lạt', cat: 'trai-cay-tuoi', price: 120000, stock: 35, unit: 'kg', image: 'dau.jpg', status: 'active', desc: 'Dâu tây Đà Lạt mọng, thơm, tươi mỗi ngày.' },
    { id: 5, name: 'Xoài cát Hòa Lộc', cat: 'trai-cay-tuoi', price: 55000, stock: 0, unit: 'kg', image: 'xoai.jpg', status: 'active', desc: 'Xoài cát Hòa Lộc ngọt, thơm, ít xơ.' },
    { id: 6, name: 'Nho tím nhập khẩu', cat: 'trai-cay-nhap-khau', price: 180000, stock: 25, unit: 'kg', image: 'nho.jpg', status: 'active', desc: 'Nho tím mọng nước, vị ngọt đậm.' },
    { id: 7, name: 'Dưa hấu', cat: 'trai-cay-tuoi', price: 18000, stock: 150, unit: 'kg', image: 'dua-hau.jpg', status: 'active', desc: 'Dưa hấu đỏ ngọt, giải nhiệt mùa hè.' },
    { id: 8, name: 'Lê vàng Hàn Quốc', cat: 'trai-cay-nhap-khau', price: 78000, stock: 60, unit: 'kg', image: 'le.jpg', status: 'active', desc: 'Lê vàng giòn, ngọt mát, nhiều nước.' },
    { id: 9, name: 'Đào Mỹ', cat: 'trai-cay-nhap-khau', price: 95000, stock: 14, unit: 'kg', image: 'dao.jpg', status: 'active', desc: 'Đào Mỹ thơm, mọng nước, vị ngọt dịu.' },
    { id: 10, name: 'Kiwi New Zealand', cat: 'trai-cay-nhap-khau', price: 130000, stock: 40, unit: 'kg', image: 'kiwi.jpg', status: 'active', desc: 'Kiwi xanh, giàu vitamin C.' },
    { id: 11, name: 'Chanh xanh', cat: 'trai-cay-tuoi', price: 25000, stock: 200, unit: 'kg', image: 'chanh.jpg', status: 'active', desc: 'Chanh xanh tươi, dùng pha nước.' },
    { id: 12, name: 'Việt quất Mỹ', cat: 'trai-cay-nhap-khau', price: 220000, stock: 7, unit: 'kg', image: 'viet-quat.jpg', status: 'active', desc: 'Việt quất tươi, giàu chất chống oxy hóa.' },
    { id: 13, name: 'Giỏ quà trái cây cao cấp', cat: 'gio-qua', price: 350000, stock: 20, unit: 'giỏ', image: 'tao.jpg', status: 'active', desc: 'Giỏ quà gồm 5 loại trái cây theo mùa.' },
    { id: 14, name: 'Nước ép cam tươi', cat: 'nuoc-ep', price: 35000, stock: 50, unit: 'chai', image: 'cam.jpg', status: 'active', desc: 'Nước ép cam nguyên chất, không đường.' },
    { id: 15, name: 'Mứt dâu sấy', cat: 'kho-hoa-qua', price: 90000, stock: 30, unit: 'hộp', image: 'dau.jpg', status: 'hidden', desc: 'Mứt dâu sấy ăn vặt, bảo quản nơi khô ráo.' }
];

const CURRENT_CUSTOMER = 'Khánh Nguyễn';

const CUSTOMERS = [
    { id: 1, name: 'Khánh Nguyễn', email: 'khanh@example.com', phone: '0912 345 678', orders: 7, spent: 1850000, rank: 'Kim cương', joined: '2026-01-12' },
    { id: 2, name: 'Long Trần', email: 'long@example.com', phone: '0903 111 222', orders: 4, spent: 960000, rank: 'Vàng', joined: '2026-02-04' },
    { id: 3, name: 'Hiếu Phạm', email: 'hieu@example.com', phone: '0987 654 321', orders: 2, spent: 320000, rank: 'Bạc', joined: '2026-03-18' },
    { id: 4, name: 'Tấn Lê', email: 'tan@example.com', phone: '0977 888 999', orders: 5, spent: 1240000, rank: 'Vàng', joined: '2026-02-22' },
    { id: 5, name: 'Ngọc Vũ', email: 'ngoc@example.com', phone: '0909 121 212', orders: 3, spent: 540000, rank: 'Bạc', joined: '2026-04-02' },
    { id: 6, name: 'Minh Hoàng', email: 'minh@example.com', phone: '0933 444 555', orders: 8, spent: 2600000, rank: 'Kim cương', joined: '2025-12-20' },
    { id: 7, name: 'Lan Phương', email: 'lan@example.com', phone: '0966 777 888', orders: 1, spent: 120000, rank: 'Bạc', joined: '2026-05-09' },
    { id: 8, name: 'Đức Anh', email: 'duc@example.com', phone: '0918 222 333', orders: 6, spent: 1520000, rank: 'Vàng', joined: '2026-01-30' }
];

const ORDERS = [
    { code: 'FF261209-001', customer: 'Khánh Nguyễn', date: '2026-12-09', total: 385000, status: 'pending_confirm', pay: 'COD', address: '12 Phố Huế, Hai Bà Trưng, Hà Nội', items: [{ name: 'Táo đỏ', qty: 2, price: 45000 }, { name: 'Dâu tây Đà Lạt', qty: 1, price: 120000 }, { name: 'Nho tím nhập khẩu', qty: 1, price: 180000 }] },
    { code: 'FF261209-002', customer: 'Long Trần', date: '2026-12-09', total: 212000, status: 'confirmed', pay: 'Chuyển khoản', address: '45 Trần Duy Hưng, Cầu Giấy, Hà Nội', items: [{ name: 'Lê vàng Hàn Quốc', qty: 2, price: 78000 }, { name: 'Chuối tiêu', qty: 1, price: 22000 }] },
    { code: 'FF261208-014', customer: 'Hiếu Phạm', date: '2026-12-08', total: 96000, status: 'delivering', pay: 'COD', address: '8 Nguyễn Trãi, Thanh Xuân, Hà Nội', items: [{ name: 'Cam sành', qty: 3, price: 32000 }] },
    { code: 'FF261208-013', customer: 'Tấn Lê', date: '2026-12-08', total: 570000, status: 'delivered', pay: 'Chuyển khoản', address: '77 Láng Hạ, Đống Đa, Hà Nội', items: [{ name: 'Giỏ quà trái cây cao cấp', qty: 1, price: 350000 }, { name: 'Việt quất Mỹ', qty: 1, price: 220000 }] },
    { code: 'FF261207-009', customer: 'Ngọc Vũ', date: '2026-12-07', total: 140000, status: 'completed', pay: 'COD', address: '23 Kim Mã, Ba Đình, Hà Nội', items: [{ name: 'Kiwi New Zealand', qty: 1, price: 130000 }] },
    { code: 'FF261207-008', customer: 'Minh Hoàng', date: '2026-12-07', total: 72000, status: 'cancelled', pay: 'COD', address: '5 Tô Hiệu, Hà Đông, Hà Nội', items: [{ name: 'Dưa hấu', qty: 4, price: 18000 }] },
    { code: 'FF261206-021', customer: 'Khánh Nguyễn', date: '2026-12-06', total: 260000, status: 'completed', pay: 'Chuyển khoản', address: '12 Phố Huế, Hai Bà Trưng, Hà Nội', items: [{ name: 'Đào Mỹ', qty: 2, price: 95000 }, { name: 'Chanh xanh', qty: 2, price: 25000 }] },
    { code: 'FF261206-020', customer: 'Lan Phương', date: '2026-12-06', total: 120000, status: 'delivered', pay: 'COD', address: '101 Xuân Thủy, Cầu Giấy, Hà Nội', items: [{ name: 'Dâu tây Đà Lạt', qty: 1, price: 120000 }] },
    { code: 'FF261205-011', customer: 'Đức Anh', date: '2026-12-05', total: 450000, status: 'completed', pay: 'Chuyển khoản', address: '9 Nguyễn Chí Thanh, Đống Đa, Hà Nội', items: [{ name: 'Nho tím nhập khẩu', qty: 1, price: 180000 }, { name: 'Lê vàng Hàn Quốc', qty: 2, price: 78000 }, { name: 'Nước ép cam tươi', qty: 3, price: 35000 }] },
    { code: 'FF261205-010', customer: 'Khánh Nguyễn', date: '2026-12-05', total: 90000, status: 'pending_confirm', pay: 'COD', address: '12 Phố Huế, Hai Bà Trưng, Hà Nội', items: [{ name: 'Mứt dâu sấy', qty: 1, price: 90000 }] }
];

const VOUCHERS = [
    { id: 1, code: 'FRESH10', desc: 'Giảm 10% cho đơn từ 100k', percent: 10, min: 100000, expiry: '2026-12-31', status: 'active' },
    { id: 2, code: 'FRUIT20', desc: 'Giảm 20% cho đơn từ 200k', percent: 20, min: 200000, expiry: '2027-01-15', status: 'active' },
    { id: 3, code: 'WEEKEND15', desc: 'Ưu đãi cuối tuần 15%', percent: 15, min: 150000, expiry: '2027-02-28', status: 'scheduled' },
    { id: 4, code: 'TET2026', desc: 'Ưu đãi Tết 25%', percent: 25, min: 300000, expiry: '2026-02-20', status: 'expired' }
];

const STATUS = {
    pending_payment: { label: 'Chờ thanh toán', badge: 'warning' },
    pending_confirm: { label: 'Chờ xác nhận', badge: 'warning' },
    confirmed: { label: 'Đã xác nhận', badge: 'info' },
    picking: { label: 'Đang nhặt hàng', badge: 'info' },
    shipped_out: { label: 'Đã xuất kho', badge: 'info' },
    delivering: { label: 'Đang giao', badge: 'info' },
    delivered: { label: 'Đã giao', badge: 'success' },
    completed: { label: 'Hoàn tất', badge: 'success' },
    cancelled: { label: 'Đã hủy', badge: 'danger' },
    rejected: { label: 'Bị từ chối', badge: 'danger' }
};
const statusBadge = (s) => {
    const st = STATUS[s] || { label: s, badge: '' };
    return `<span class="badge badge-${st.badge}">${st.label}</span>`;
};

const productById = (id) => PRODUCTS.find((p) => p.id === Number(id));
const catName = (id) => CATEGORIES.find((c) => c.id === id)?.name || id;
const productImg = (p) => `/images/${p.image}`;

/* =====================================================================
   GIỎ HÀNG (localStorage)
   ===================================================================== */
const CART_KEY = 'ff_cart';
const VOUCHER_KEY = 'ff_voucher';
const ORDERS_KEY = 'ff_orders';

const getCart = () => { try { return JSON.parse(localStorage.getItem(CART_KEY)) || []; } catch { return []; } };
const saveCart = (cart) => { localStorage.setItem(CART_KEY, JSON.stringify(cart)); updateCartBadge(); };
const cartCount = () => getCart().reduce((s, l) => s + l.qty, 0);

function updateCartBadge() {
    const n = cartCount();
    $$('[data-cart-count]').forEach((el) => {
        el.textContent = n;
        el.style.display = n ? 'grid' : 'none';
    });
}

function addToCart(id, qty = 1) {
    const p = productById(id);
    if (!p) return;
    if (p.stock <= 0) { toast(`${p.name} đã hết hàng`, 'error'); return; }
    const cart = getCart();
    const line = cart.find((l) => l.id === p.id);
    if (line) line.qty = Math.min(line.qty + qty, 99);
    else cart.push({ id: p.id, qty });
    saveCart(cart);
    toast(`Đã thêm ${p.name} vào giỏ hàng`, 'success');
}

const getVoucher = () => { try { return JSON.parse(localStorage.getItem(VOUCHER_KEY)); } catch { return null; } };

function cartTotals() {
    const cart = getCart();
    const subtotal = cart.reduce((s, l) => {
        const p = productById(l.id);
        return s + (p ? p.price * l.qty : 0);
    }, 0);
    const baseShipping = subtotal === 0 ? 0 : (subtotal >= 300000 ? 0 : 25000);
    const voucher = getVoucher();
    const discount = voucher && subtotal >= voucher.min ? Math.round((subtotal * voucher.percent) / 100) : 0;
    return { cart, subtotal, baseShipping, discount, total: Math.max(0, subtotal + baseShipping - discount), voucher };
}

/* =====================================================================
   TRANG CHỦ
   ===================================================================== */
function productCard(p) {
    return `
    <article class="card product-card">
        <a href="/san-pham/${p.id}" class="thumb"><img src="${productImg(p)}" alt="${esc(p.name)}" loading="lazy"></a>
        <div class="body">
            <div class="small muted">${catName(p.cat)}</div>
            <h3><a href="/san-pham/${p.id}" style="text-decoration:none">${esc(p.name)}</a></h3>
            <div class="foot">
                <span class="price">${money(p.price)} <small>/${p.unit}</small></span>
                <button class="btn btn-primary btn-sm" type="button" data-add="${p.id}" ${p.stock <= 0 ? 'disabled' : ''} aria-label="Thêm ${esc(p.name)} vào giỏ">+</button>
            </div>
        </div>
    </article>`;
}

function bindAddButtons(root = document) {
    $$('[data-add]', root).forEach((b) =>
        b.addEventListener('click', () => addToCart(Number(b.dataset.add)))
    );
}

function initHome() {
    const grid = $('[data-featured-products]');
    if (grid) grid.innerHTML = PRODUCTS.filter((p) => p.status === 'active').slice(0, 8).map(productCard).join('');
    bindAddButtons();
}

/* =====================================================================
   DANH SÁCH SẢN PHẨM (Customer)
   ===================================================================== */
function initShop() {
    const grid = $('#shopGrid');
    if (!grid) return;
    const params = new URLSearchParams(location.search);
    const state = { q: params.get('q') || '', cat: params.get('cat') || '', sort: 'default', stock: '', page: 1 };
    const pageSize = 8;

    const search = $('#shopSearch');
    const category = $('#shopCategory');
    const sort = $('#shopSort');
    const stock = $('#shopStock');
    search.value = state.q;
    category.value = state.cat;

    function filtered() {
        let list = PRODUCTS.filter((p) => p.status === 'active');
        if (state.q) list = list.filter((p) => p.name.toLowerCase().includes(state.q.toLowerCase()));
        if (state.cat) list = list.filter((p) => p.cat === state.cat);
        if (state.stock === 'in') list = list.filter((p) => p.stock > 0);
        if (state.stock === 'out') list = list.filter((p) => p.stock <= 0);
        if (state.sort === 'price-asc') list.sort((a, b) => a.price - b.price);
        if (state.sort === 'price-desc') list.sort((a, b) => b.price - a.price);
        if (state.sort === 'name') list.sort((a, b) => a.name.localeCompare(b.name, 'vi'));
        return list;
    }

    function render() {
        const list = filtered();
        const pages = Math.max(1, Math.ceil(list.length / pageSize));
        state.page = Math.min(state.page, pages);
        const slice = list.slice((state.page - 1) * pageSize, state.page * pageSize);
        grid.innerHTML = slice.map(productCard).join('');
        $('#shopEmpty').hidden = list.length > 0;
        $('#shopCount').textContent = `${list.length} sản phẩm`;
        renderPagination($('#shopPagination'), state.page, pages, (p) => { state.page = p; render(); window.scrollTo({ top: 0, behavior: 'smooth' }); });
        bindAddButtons(grid);
    }

    let t;
    search.addEventListener('input', () => { clearTimeout(t); t = setTimeout(() => { state.q = search.value; state.page = 1; render(); }, 200); });
    category.addEventListener('change', () => { state.cat = category.value; state.page = 1; render(); });
    sort.addEventListener('change', () => { state.sort = sort.value; state.page = 1; render(); });
    stock.addEventListener('change', () => { state.stock = stock.value; state.page = 1; render(); });
    render();
}

/* =====================================================================
   CHI TIẾT SẢN PHẨM
   ===================================================================== */
function initProductDetail() {
    const root = $('#detailRoot');
    if (!root) return;
    const id = Number(document.body.dataset.productId);
    const p = productById(id) || PRODUCTS[0];

    $('#detailImage').src = productImg(p);
    $('#detailImage').alt = p.name;
    $('#detailCategory').textContent = catName(p.cat);
    $('#detailName').textContent = p.name;
    $('#detailMeta').textContent = `Mã SP${String(p.id).padStart(3, '0')} · ${p.stock > 0 ? 'Còn ' + p.stock + ' ' + p.unit : 'Hết hàng'}`;
    $('#detailPrice').innerHTML = `${money(p.price)} <small>/${p.unit}</small>`;
    $('#detailDesc').textContent = p.desc;

    const qty = $('#detailQty');
    $$('[data-qty]').forEach((b) =>
        b.addEventListener('click', () => {
            const v = Number(qty.value) + Number(b.dataset.qty);
            qty.value = Math.min(50, Math.max(1, v));
        })
    );
    $('#detailAdd').addEventListener('click', () => addToCart(p.id, Math.max(1, Number(qty.value) || 1)));

    const related = PRODUCTS.filter((x) => x.cat === p.cat && x.id !== p.id).slice(0, 4);
    const pool = related.length ? related : PRODUCTS.filter((x) => x.id !== p.id).slice(0, 4);
    $('#relatedGrid').innerHTML = pool.map(productCard).join('');
    bindAddButtons($('#relatedGrid'));
}

/* =====================================================================
   GIỎ HÀNG
   ===================================================================== */
function initCart() {
    const body = $('#cartBody');
    if (!body) return;

    function render() {
        const { cart, subtotal, baseShipping, discount, total, voucher } = cartTotals();
        const rows = cart.map((l) => {
            const p = productById(l.id);
            if (!p) return '';
            return `
            <tr>
                <td>
                    <div style="display:flex;gap:12px;align-items:center">
                        <img class="thumb-sm" src="${productImg(p)}" alt="">
                        <div><strong>${esc(p.name)}</strong><div class="small muted">${money(p.price)} / ${p.unit}</div></div>
                    </div>
                </td>
                <td>${money(p.price)}</td>
                <td>
                    <div class="qty-input">
                        <button type="button" data-cart-dec="${p.id}" aria-label="Giảm">−</button>
                        <input value="${l.qty}" readonly aria-label="Số lượng">
                        <button type="button" data-cart-inc="${p.id}" aria-label="Tăng">+</button>
                    </div>
                </td>
                <td><strong>${money(p.price * l.qty)}</strong></td>
                <td><button class="btn btn-ghost btn-sm text-danger" type="button" data-cart-remove="${p.id}">Xóa</button></td>
            </tr>`;
        }).join('');
        body.innerHTML = rows;
        $('#cartTable').hidden = cart.length === 0;
        $('#cartEmpty').hidden = cart.length > 0;

        $('#sumSubtotal').textContent = money(subtotal);
        $('#sumShipping').textContent = baseShipping === 0 && subtotal > 0 ? 'Miễn phí' : money(baseShipping);
        $('#sumDiscount').textContent = '-' + money(discount);
        $('#sumTotal').textContent = money(total);
        $('#voucherMsg').hidden = !voucher;
        if (voucher) $('#voucherMsg').textContent = `Đã áp dụng ${voucher.code} (-${voucher.percent}%)`;

        $$('[data-cart-inc]').forEach((b) => b.addEventListener('click', () => changeQty(Number(b.dataset.cartInc), 1)));
        $$('[data-cart-dec]').forEach((b) => b.addEventListener('click', () => changeQty(Number(b.dataset.cartDec), -1)));
        $$('[data-cart-remove]').forEach((b) => b.addEventListener('click', () => {
            saveCart(getCart().filter((l) => l.id !== Number(b.dataset.cartRemove)));
            toast('Đã xóa sản phẩm khỏi giỏ', 'success');
            render();
        }));
    }

    function changeQty(id, delta) {
        const cart = getCart();
        const line = cart.find((l) => l.id === id);
        if (!line) return;
        line.qty = Math.max(1, Math.min(99, line.qty + delta));
        saveCart(cart);
        render();
    }

    $('#voucherApply').addEventListener('click', () => {
        const code = $('#voucherInput').value.trim().toUpperCase();
        if (!code) { toast('Nhập mã giảm giá', 'warning'); return; }
        const v = VOUCHERS.find((x) => x.code === code && x.status === 'active');
        const { subtotal } = cartTotals();
        if (!v) { toast('Mã giảm giá không hợp lệ hoặc đã hết hạn', 'error'); return; }
        if (subtotal < v.min) { toast(`Đơn cần tối thiểu ${money(v.min)} để dùng mã này`, 'error'); return; }
        localStorage.setItem(VOUCHER_KEY, JSON.stringify({ code: v.code, percent: v.percent, min: v.min }));
        toast(`Đã áp dụng mã ${v.code}`, 'success');
        render();
    });

    render();
}

/* =====================================================================
   THANH TOÁN
   ===================================================================== */
function initCheckout() {
    const form = $('#checkoutForm');
    if (!form) return;

    function shippingFee(subtotal, method) {
        if (subtotal === 0) return 0;
        if (method === 'express') return 45000;
        return subtotal >= 300000 ? 0 : 25000;
    }

    function render() {
        const { cart, subtotal, discount, total } = cartTotals();
        $('#checkoutItems').innerHTML = cart.length
            ? cart.map((l) => {
                const p = productById(l.id);
                return `<div class="summary-row small"><span>${esc(p.name)} × ${l.qty}</span><strong>${money(p.price * l.qty)}</strong></div>`;
            }).join('')
            : '<p class="muted">Giỏ hàng đang trống.</p>';
        const ship = shippingFee(subtotal, $('input[name="ship"]:checked')?.value);
        $('#ckSubtotal').textContent = money(subtotal);
        $('#ckShipping').textContent = ship ? money(ship) : 'Miễn phí';
        $('#ckDiscount').textContent = '-' + money(discount);
        $('#ckTotal').textContent = money(Math.max(0, subtotal + ship - discount));
    }

    $$('input[name="ship"]').forEach((r) => r.addEventListener('change', render));
    render();

    form.addEventListener('submit', (e) => {
        e.preventDefault();
        const { cart, subtotal, discount } = cartTotals();
        if (!cart.length) { toast('Giỏ hàng đang trống, hãy thêm sản phẩm', 'error'); return; }

        const name = $('#ckName').value.trim();
        const phone = $('#ckPhone').value.trim();
        const address = $('#ckAddress').value.trim();
        if (!name || !phone || !address) { toast('Vui lòng nhập họ tên, số điện thoại và địa chỉ', 'error'); return; }
        if (!/^0\d{9,10}$/.test(phone.replace(/\s/g, ''))) { toast('Số điện thoại chưa hợp lệ (bắt đầu bằng 0)', 'error'); return; }

        const ship = shippingFee(subtotal, $('input[name="ship"]:checked')?.value);
        const code = 'FF' + new Date().toISOString().slice(2, 10).replace(/-/g, '') + '-' + String(Math.floor(Math.random() * 900) + 100);
        const order = {
            code, customer: CURRENT_CUSTOMER, date: todayISO(), status: 'pending_confirm',
            total: Math.max(0, subtotal + ship - discount),
            pay: $('input[name="pay"]:checked')?.value === 'bank' ? 'Chuyển khoản' : 'COD',
            address: `${address}, ${$('#ckDistrict').value}, Hà Nội`, phone,
            items: cart.map((l) => { const p = productById(l.id); return { name: p.name, qty: l.qty, price: p.price }; })
        };
        const saved = JSON.parse(localStorage.getItem(ORDERS_KEY) || '[]');
        saved.unshift(order);
        localStorage.setItem(ORDERS_KEY, JSON.stringify(saved));
        saveCart([]);
        localStorage.removeItem(VOUCHER_KEY);
        $('#successOrderCode').textContent = code;
        openModal('orderSuccessModal');
        toast('Đặt hàng thành công (mô phỏng)', 'success');
    });
}

/* =====================================================================
   ĐƠN HÀNG CỦA TÔI
   ===================================================================== */
function initMyOrders() {
    const list = $('#myOrdersList');
    if (!list) return;
    const state = { q: '', status: '' };

    function myOrders() {
        const placed = JSON.parse(localStorage.getItem(ORDERS_KEY) || '[]');
        return [...placed, ...ORDERS.filter((o) => o.customer === CURRENT_CUSTOMER)];
    }

    function render() {
        let orders = myOrders();
        if (state.q) orders = orders.filter((o) => o.code.toLowerCase().includes(state.q.toLowerCase()));
        if (state.status) orders = orders.filter((o) => o.status === state.status);

        list.innerHTML = orders.map((o) => `
            <article class="card order-card">
                <div class="top">
                    <div><strong>${o.code}</strong> <span class="muted small">· ${fmtDate(o.date)}</span></div>
                    ${statusBadge(o.status)}
                </div>
                <div class="items">${o.items.map((i) => `${esc(i.name)} × ${i.qty}`).join(' · ')}</div>
                <div class="top" style="align-items:center">
                    <strong class="price">${money(o.total)}</strong>
                    <div style="display:flex;gap:8px">
                        <button class="btn btn-outline btn-sm" type="button" data-order-view="${o.code}">Xem chi tiết</button>
                        ${['pending_payment', 'pending_confirm'].includes(o.status) ? `<button class="btn btn-ghost btn-sm text-danger" type="button" data-order-cancel="${o.code}">Hủy đơn</button>` : ''}
                    </div>
                </div>
            </article>`).join('');

        $('#myOrdersEmpty').hidden = orders.length > 0;

        $$('[data-order-view]', list).forEach((b) => b.addEventListener('click', () => showDetail(b.dataset.orderView)));
        $$('[data-order-cancel]', list).forEach((b) => b.addEventListener('click', () => {
            openConfirm('Bạn chắc chắn muốn hủy đơn ' + b.dataset.orderCancel + '?', () => {
                const code = b.dataset.orderCancel;
                const saved = JSON.parse(localStorage.getItem(ORDERS_KEY) || '[]');
                const idx = saved.findIndex((o) => o.code === code);
                if (idx >= 0) { saved[idx].status = 'cancelled'; localStorage.setItem(ORDERS_KEY, JSON.stringify(saved)); }
                else { const o = ORDERS.find((x) => x.code === code); if (o) o.status = 'cancelled'; }
                toast('Đã hủy đơn ' + code, 'success');
                render();
            });
        }));
    }

    function showDetail(code) {
        const o = myOrders().find((x) => x.code === code);
        if (!o) return;
        $('#orderDetailBody').innerHTML = `
            <div class="summary-list">
                <div class="summary-row"><span>Mã đơn</span><strong>${o.code}</strong></div>
                <div class="summary-row"><span>Ngày đặt</span><span>${fmtDate(o.date)}</span></div>
                <div class="summary-row"><span>Trạng thái</span>${statusBadge(o.status)}</div>
                <div class="summary-row"><span>Thanh toán</span><span>${o.pay}</span></div>
                <div class="summary-row"><span>Địa chỉ</span><span style="text-align:right">${esc(o.address)}</span></div>
            </div>
            <table class="data-table mt-16">
                <thead><tr><th>Sản phẩm</th><th>SL</th><th>Đơn giá</th><th>Thành tiền</th></tr></thead>
                <tbody>${o.items.map((i) => `<tr><td>${esc(i.name)}</td><td>${i.qty}</td><td>${money(i.price)}</td><td>${money(i.price * i.qty)}</td></tr>`).join('')}</tbody>
            </table>
            <div class="summary-row total mt-16"><span>Tổng cộng</span><span>${money(o.total)}</span></div>`;
        openModal('orderDetailModal');
    }

    $('#orderSearch').addEventListener('input', (e) => { state.q = e.target.value; render(); });
    $('#orderStatusFilter').addEventListener('change', (e) => { state.status = e.target.value; render(); });
    render();
}

/* =====================================================================
   ADMIN - DASHBOARD
   ===================================================================== */
function reportData(days) {
    const out = [];
    let seed = 7;
    const rnd = () => { seed = (seed * 9301 + 49297) % 233280; return seed / 233280; };
    for (let i = days - 1; i >= 0; i--) {
        const d = new Date();
        d.setDate(d.getDate() - i);
        const orders = Math.round(18 + rnd() * 32);
        const revenue = Math.round((orders * (260000 + rnd() * 220000)) / 1000) * 1000;
        out.push({
            date: d, orders, revenue,
            completed: Math.round(orders * (0.68 + rnd() * 0.2)),
            cancelled: Math.round(orders * (0.03 + rnd() * 0.08))
        });
    }
    return out;
}

function renderBarChart(el, data, valueKey, labelFn) {
    if (!el) return;
    const max = Math.max(...data.map((d) => d[valueKey]), 1);
    el.innerHTML = data.map((d) => `
        <div class="bar" title="${labelFn(d)}: ${money(d[valueKey])}">
            <div class="fill" style="height:${Math.max(6, (d[valueKey] / max) * 100)}%"></div>
            <div class="cap">${labelFn(d)}</div>
        </div>`).join('');
}

function initAdminDashboard() {
    const data = reportData(7);
    renderBarChart($('[data-bar-chart]'), data, 'revenue', (d) => d.date.getDate() + '/' + (d.date.getMonth() + 1));

    const best = [...PRODUCTS].sort((a, b) => b.price - a.price).slice(0, 4);
    const sold = [86, 64, 52, 41];
    $('[data-best-sellers]').innerHTML = best.map((p, i) => `
        <div class="mini-item">
            <img class="thumb-sm" src="${productImg(p)}" alt="">
            <div class="grow"><strong>${esc(p.name)}</strong><span class="small muted">${catName(p.cat)}</span></div>
            <span class="badge badge-success">${sold[i]} ${p.unit}</span>
        </div>`).join('');

    $('[data-recent-orders]').innerHTML = ORDERS.slice(0, 5).map((o) => `
        <tr><td><strong>${o.code}</strong></td><td>${esc(o.customer)}</td><td>${money(o.total)}</td><td>${statusBadge(o.status)}</td></tr>`).join('');

    const low = PRODUCTS.filter((p) => p.stock < 20).sort((a, b) => a.stock - b.stock);
    $('[data-low-stock]').innerHTML = low.map((p) => `
        <div class="mini-item">
            <img class="thumb-sm" src="${productImg(p)}" alt="">
            <div class="grow"><strong>${esc(p.name)}</strong><span class="small muted">${catName(p.cat)}</span></div>
            <span class="badge ${p.stock === 0 ? 'badge-danger' : 'badge-warning'}">${p.stock === 0 ? 'Hết hàng' : p.stock + ' ' + p.unit}</span>
        </div>`).join('') || '<p class="muted">Không có cảnh báo.</p>';
}

/* =====================================================================
   ADMIN - SẢN PHẨM (CRUD mock)
   ===================================================================== */
function initAdminProducts() {
    const tbody = $('#productTableBody');
    if (!tbody) return;
    let items = PRODUCTS.map((p) => ({ ...p }));
    const state = { q: '', cat: '', status: '', page: 1 };
    const pageSize = 6;

    function filtered() {
        let list = items;
        if (state.q) list = list.filter((p) => p.name.toLowerCase().includes(state.q.toLowerCase()));
        if (state.cat) list = list.filter((p) => p.cat === state.cat);
        if (state.status) list = list.filter((p) => p.status === state.status);
        return list;
    }

    function render() {
        const list = filtered();
        const pages = Math.max(1, Math.ceil(list.length / pageSize));
        state.page = Math.min(state.page, pages);
        const slice = list.slice((state.page - 1) * pageSize, state.page * pageSize);
        tbody.innerHTML = slice.map((p) => `
            <tr>
                <td>
                    <div style="display:flex;gap:10px;align-items:center">
                        <img class="thumb-sm" src="${productImg(p)}" alt="">
                        <div><strong>${esc(p.name)}</strong><div class="small muted">SP${String(p.id).padStart(3, '0')}</div></div>
                    </div>
                </td>
                <td>${catName(p.cat)}</td>
                <td>${money(p.price)}</td>
                <td>${p.stock} ${p.unit}</td>
                <td>${p.status === 'active' ? '<span class="badge badge-success">Đang bán</span>' : '<span class="badge">Tạm ẩn</span>'}</td>
                <td>
                    <div class="cell-actions">
                        <button class="btn btn-ghost btn-sm" type="button" data-act="view" data-id="${p.id}">Xem</button>
                        <button class="btn btn-outline btn-sm" type="button" data-act="edit" data-id="${p.id}">Sửa</button>
                        <button class="btn btn-ghost btn-sm text-danger" type="button" data-act="delete" data-id="${p.id}">Xóa</button>
                    </div>
                </td>
            </tr>`).join('') || '<tr><td colspan="6" class="muted" style="text-align:center;padding:32px">Không có sản phẩm phù hợp.</td></tr>';

        $('#productCount').textContent = `${list.length} sản phẩm`;
        renderPagination($('#productPagination'), state.page, pages, (p) => { state.page = p; render(); });

        $$('[data-act]', tbody).forEach((b) => b.addEventListener('click', () => {
            const p = items.find((x) => x.id === Number(b.dataset.id));
            if (!p) return;
            if (b.dataset.act === 'view') viewProduct(p);
            if (b.dataset.act === 'edit') openProductForm(p);
            if (b.dataset.act === 'delete') openConfirm(`Xóa sản phẩm "${p.name}"?`, () => {
                items = items.filter((x) => x.id !== p.id);
                toast('Đã xóa ' + p.name, 'success');
                render();
            });
        }));
    }

    function viewProduct(p) {
        $('#productDetailBody').innerHTML = `
            <div style="display:flex;gap:16px;align-items:flex-start">
                <img src="${productImg(p)}" alt="" style="width:120px;height:120px;object-fit:cover;border-radius:12px">
                <div>
                    <h3 style="margin:0 0 6px">${esc(p.name)}</h3>
                    <div class="small muted">${catName(p.cat)}</div>
                    <div class="price mt-16">${money(p.price)} / ${p.unit}</div>
                    <div class="mt-16">${p.status === 'active' ? '<span class="badge badge-success">Đang bán</span>' : '<span class="badge">Tạm ẩn</span>'}</div>
                </div>
            </div>
            <p class="mt-24">${esc(p.desc)}</p>
            <div class="summary-list mt-16">
                <div class="summary-row"><span>Tồn kho</span><strong>${p.stock} ${p.unit}</strong></div>
                <div class="summary-row"><span>Giá trị tồn</span><strong>${money(p.stock * p.price)}</strong></div>
            </div>`;
        openModal('productDetailModal');
    }

    function openProductForm(p) {
        $('#productModalTitle').textContent = p ? 'Sửa sản phẩm' : 'Thêm sản phẩm';
        $('#productId').value = p ? p.id : '';
        $('#productName').value = p ? p.name : '';
        $('#productCatSelect').value = p ? p.cat : 'trai-cay-tuoi';
        $('#productPrice').value = p ? p.price : '';
        $('#productStock').value = p ? p.stock : '';
        $('#productStatusSelect').value = p ? p.status : 'active';
        $('#productDesc').value = p ? p.desc : '';
        openModal('productModal');
    }

    $('#productForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const name = $('#productName').value.trim();
        const price = Number($('#productPrice').value);
        const stock = Number($('#productStock').value);
        if (!name || !price || stock < 0) { toast('Nhập tên, giá và tồn kho hợp lệ', 'error'); return; }

        const id = Number($('#productId').value);
        const data = {
            name, price, stock,
            cat: $('#productCatSelect').value,
            status: $('#productStatusSelect').value,
            desc: $('#productDesc').value.trim()
        };
        if (id) {
            const p = items.find((x) => x.id === id);
            Object.assign(p, data);
            toast('Đã cập nhật ' + name, 'success');
        } else {
            const p = { id: Math.max(...items.map((x) => x.id)) + 1, unit: 'kg', image: 'tao.jpg', ...data };
            items.unshift(p);
            toast('Đã thêm ' + name, 'success');
        }
        $('#productModal').classList.remove('open');
        render();
    });

    $$('[data-product-create]').forEach((b) => b.addEventListener('click', () => openProductForm(null)));
    $('#productSearch').addEventListener('input', (e) => { state.q = e.target.value; state.page = 1; render(); });
    $('#productCategory').addEventListener('change', (e) => { state.cat = e.target.value; state.page = 1; render(); });
    $('#productStatus').addEventListener('change', (e) => { state.status = e.target.value; state.page = 1; render(); });
    render();
}

/* =====================================================================
   ADMIN - DANH MỤC
   ===================================================================== */
function initAdminCategories() {
    const tbody = $('#categoryTableBody');
    if (!tbody) return;
    let items = CATEGORIES.map((c) => ({ ...c }));

    function render() {
        tbody.innerHTML = items.map((c) => {
            const count = PRODUCTS.filter((p) => p.cat === c.id).length;
            return `
            <tr>
                <td><strong>${esc(c.name)}</strong></td>
                <td><code>${c.id}</code></td>
                <td><span class="badge badge-info">${count}</span></td>
                <td class="muted">${esc(c.desc)}</td>
                <td>
                    <div class="cell-actions">
                        <button class="btn btn-outline btn-sm" type="button" data-edit="${c.id}">Sửa</button>
                        <button class="btn btn-ghost btn-sm text-danger" type="button" data-delete="${c.id}">Xóa</button>
                    </div>
                </td>
            </tr>`;
        }).join('') || '<tr><td colspan="5" class="muted" style="text-align:center;padding:32px">Chưa có danh mục.</td></tr>';

        $$('[data-edit]', tbody).forEach((b) => b.addEventListener('click', () => openForm(items.find((c) => c.id === b.dataset.edit))));
        $$('[data-delete]', tbody).forEach((b) => b.addEventListener('click', () => {
            const c = items.find((x) => x.id === b.dataset.delete);
            const count = PRODUCTS.filter((p) => p.cat === c.id).length;
            if (count > 0) { toast(`Không xóa được: còn ${count} sản phẩm trong "${c.name}"`, 'error'); return; }
            openConfirm(`Xóa danh mục "${c.name}"?`, () => {
                items = items.filter((x) => x.id !== c.id);
                toast('Đã xóa danh mục', 'success');
                render();
            });
        }));
    }

    function openForm(c) {
        $('#categoryModalTitle').textContent = c ? 'Sửa danh mục' : 'Thêm danh mục';
        $('#categoryId').value = c ? c.id : '';
        $('#categoryName').value = c ? c.name : '';
        $('#categoryDesc').value = c ? c.desc : '';
        openModal('categoryModal');
    }

    $('#categoryForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const name = $('#categoryName').value.trim();
        if (!name) { toast('Nhập tên danh mục', 'error'); return; }
        const id = $('#categoryId').value;
        if (id) {
            const c = items.find((x) => x.id === id);
            c.name = name;
            c.desc = $('#categoryDesc').value.trim();
            toast('Đã cập nhật danh mục', 'success');
        } else {
            items.push({ id: name.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, ''), name, desc: $('#categoryDesc').value.trim() });
            toast('Đã thêm danh mục', 'success');
        }
        $('#categoryModal').classList.remove('open');
        render();
    });

    $$('[data-category-create]').forEach((b) => b.addEventListener('click', () => openForm(null)));
    render();
}

/* =====================================================================
   ADMIN - ĐƠN HÀNG
   ===================================================================== */
function initAdminOrders() {
    const tbody = $('#adminOrderTableBody');
    if (!tbody) return;
    let items = ORDERS.map((o) => ({ ...o }));
    const state = { q: '', status: '', page: 1 };
    const pageSize = 6;

    function filtered() {
        let list = items;
        if (state.q) list = list.filter((o) => o.code.toLowerCase().includes(state.q.toLowerCase()) || o.customer.toLowerCase().includes(state.q.toLowerCase()));
        if (state.status) list = list.filter((o) => o.status === state.status);
        return list;
    }

    function render() {
        const list = filtered();
        const pages = Math.max(1, Math.ceil(list.length / pageSize));
        state.page = Math.min(state.page, pages);
        const slice = list.slice((state.page - 1) * pageSize, state.page * pageSize);
        tbody.innerHTML = slice.map((o) => `
            <tr>
                <td><strong>${o.code}</strong></td>
                <td>${esc(o.customer)}</td>
                <td>${fmtDate(o.date)}</td>
                <td>${money(o.total)}</td>
                <td>${statusBadge(o.status)}</td>
                <td>
                    <div class="cell-actions">
                        <button class="btn btn-outline btn-sm" type="button" data-view="${o.code}">Chi tiết</button>
                        ${o.status === 'pending_confirm' ? `<button class="btn btn-primary btn-sm" type="button" data-approve="${o.code}">Duyệt</button>` : ''}
                    </div>
                </td>
            </tr>`).join('') || '<tr><td colspan="6" class="muted" style="text-align:center;padding:32px">Không có đơn hàng.</td></tr>';

        $('#adminOrderCount').textContent = `${list.length} đơn`;
        renderPagination($('#adminOrderPagination'), state.page, pages, (p) => { state.page = p; render(); });

        $$('[data-view]', tbody).forEach((b) => b.addEventListener('click', () => view(b.dataset.view)));
        $$('[data-approve]', tbody).forEach((b) => b.addEventListener('click', () => {
            const o = items.find((x) => x.code === b.dataset.approve);
            o.status = 'confirmed';
            toast('Đã duyệt đơn ' + o.code, 'success');
            render();
        }));
    }

    function view(code) {
        const o = items.find((x) => x.code === code);
        if (!o) return;
        $('#adminOrderBody').innerHTML = `
            <div class="summary-list">
                <div class="summary-row"><span>Mã đơn</span><strong>${o.code}</strong></div>
                <div class="summary-row"><span>Khách hàng</span><span>${esc(o.customer)}</span></div>
                <div class="summary-row"><span>Ngày đặt</span><span>${fmtDate(o.date)}</span></div>
                <div class="summary-row"><span>Thanh toán</span><span>${o.pay}</span></div>
                <div class="summary-row"><span>Trạng thái</span><span id="adminOrderStatusBadge">${statusBadge(o.status)}</span></div>
                <div class="summary-row"><span>Địa chỉ</span><span style="text-align:right">${esc(o.address)}</span></div>
            </div>
            <table class="data-table mt-16">
                <thead><tr><th>Sản phẩm</th><th>SL</th><th>Đơn giá</th><th>Thành tiền</th></tr></thead>
                <tbody>${o.items.map((i) => `<tr><td>${esc(i.name)}</td><td>${i.qty}</td><td>${money(i.price)}</td><td>${money(i.price * i.qty)}</td></tr>`).join('')}</tbody>
            </table>
            <div class="summary-row total mt-16"><span>Tổng cộng</span><span>${money(o.total)}</span></div>`;

        $('#adminOrderActions').innerHTML = `
            <select class="select" id="orderStatusSelect" style="width:auto;margin-right:auto">
                ${Object.keys(STATUS).map((s) => `<option value="${s}" ${s === o.status ? 'selected' : ''}>${STATUS[s].label}</option>`).join('')}
            </select>
            <button class="btn btn-outline" type="button" data-modal-close>Đóng</button>
            <button class="btn btn-primary" type="button" id="orderStatusUpdate">Cập nhật trạng thái</button>`;
        openModal('adminOrderModal');

        $('#orderStatusUpdate').addEventListener('click', () => {
            const next = $('#orderStatusSelect').value;
            if (next === o.status) { toast('Trạng thái không thay đổi', 'warning'); return; }
            if (next === 'rejected' && !confirmReason()) return;
            o.status = next;
            toast(`Đơn ${o.code}: ${STATUS[next].label}`, 'success');
            $('#adminOrderModal').classList.remove('open');
            render();
        });
    }

    function confirmReason() {
        const reason = prompt('Lý do từ chối đơn (bắt buộc):');
        if (!reason || !reason.trim()) { toast('Phải nhập lý do từ chối', 'error'); return false; }
        return true;
    }

    $('#adminOrderSearch').addEventListener('input', (e) => { state.q = e.target.value; state.page = 1; render(); });
    $('#adminOrderStatus').addEventListener('change', (e) => { state.status = e.target.value; state.page = 1; render(); });
    render();
}

/* =====================================================================
   ADMIN - KHÁCH HÀNG
   ===================================================================== */
function initAdminCustomers() {
    const tbody = $('#customerTableBody');
    if (!tbody) return;
    const state = { q: '', rank: '', page: 1 };
    const pageSize = 6;

    function filtered() {
        let list = CUSTOMERS;
        if (state.q) {
            const q = state.q.toLowerCase();
            list = list.filter((c) => c.name.toLowerCase().includes(q) || c.email.toLowerCase().includes(q) || c.phone.includes(q));
        }
        if (state.rank) list = list.filter((c) => c.rank === state.rank);
        return list;
    }

    function render() {
        const list = filtered();
        const pages = Math.max(1, Math.ceil(list.length / pageSize));
        state.page = Math.min(state.page, pages);
        const slice = list.slice((state.page - 1) * pageSize, state.page * pageSize);
        tbody.innerHTML = slice.map((c) => `
            <tr>
                <td><div style="display:flex;gap:10px;align-items:center"><span class="avatar" style="width:34px;height:34px;font-size:13px">${initials(c.name)}</span><strong>${esc(c.name)}</strong></div></td>
                <td><div>${esc(c.email)}</div><div class="small muted">${c.phone}</div></td>
                <td>${c.orders}</td>
                <td>${money(c.spent)}</td>
                <td><span class="badge ${c.rank === 'Kim cương' ? 'badge-success' : c.rank === 'Vàng' ? 'badge-warning' : 'badge-info'}">${c.rank}</span></td>
                <td><button class="btn btn-outline btn-sm" type="button" data-customer="${c.id}">Chi tiết</button></td>
            </tr>`).join('') || '<tr><td colspan="6" class="muted" style="text-align:center;padding:32px">Không có khách hàng.</td></tr>';

        $('#customerCount').textContent = `${list.length} khách hàng`;
        renderPagination($('#customerPagination'), state.page, pages, (p) => { state.page = p; render(); });

        $$('[data-customer]', tbody).forEach((b) => b.addEventListener('click', () => {
            const c = CUSTOMERS.find((x) => x.id === Number(b.dataset.customer));
            $('#customerModalBody').innerHTML = `
                <div style="display:flex;gap:12px;align-items:center;margin-bottom:16px">
                    <span class="avatar">${initials(c.name)}</span>
                    <div><h3 style="margin:0">${esc(c.name)}</h3><div class="small muted">Thành viên từ ${fmtDate(c.joined)}</div></div>
                </div>
                <div class="summary-list">
                    <div class="summary-row"><span>Email</span><span>${esc(c.email)}</span></div>
                    <div class="summary-row"><span>Điện thoại</span><span>${c.phone}</span></div>
                    <div class="summary-row"><span>Hạng</span><span class="badge badge-success">${c.rank}</span></div>
                    <div class="summary-row"><span>Số đơn</span><strong>${c.orders}</strong></div>
                    <div class="summary-row"><span>Tổng chi tiêu</span><strong>${money(c.spent)}</strong></div>
                </div>`;
            openModal('customerModal');
        }));
    }

    $('#customerSearch').addEventListener('input', (e) => { state.q = e.target.value; state.page = 1; render(); });
    $('#customerRank').addEventListener('change', (e) => { state.rank = e.target.value; state.page = 1; render(); });
    render();
}

function initials(name) {
    return name.split(' ').filter(Boolean).slice(-2).map((w) => w[0]).join('').toUpperCase();
}

/* =====================================================================
   ADMIN - TỒN KHO
   ===================================================================== */
function initAdminInventory() {
    const tbody = $('#inventoryTableBody');
    if (!tbody) return;
    let items = PRODUCTS.map((p) => ({ ...p, updatedAt: todayISO() }));
    const state = { q: '', filter: '', page: 1 };
    const pageSize = 6;

    const level = (s) => (s <= 0 ? 'out' : s < 20 ? 'low' : 'ok');
    const levelBadge = (s) => ({
        out: '<span class="badge badge-danger">Hết hàng</span>',
        low: '<span class="badge badge-warning">Sắp hết</span>',
        ok: '<span class="badge badge-success">Đủ hàng</span>'
    }[level(s)]);

    function filtered() {
        let list = items;
        if (state.q) list = list.filter((p) => p.name.toLowerCase().includes(state.q.toLowerCase()));
        if (state.filter) list = list.filter((p) => level(p.stock) === state.filter);
        return list;
    }

    function render() {
        const list = filtered();
        const pages = Math.max(1, Math.ceil(list.length / pageSize));
        state.page = Math.min(state.page, pages);
        const slice = list.slice((state.page - 1) * pageSize, state.page * pageSize);
        tbody.innerHTML = slice.map((p) => `
            <tr>
                <td><div style="display:flex;gap:10px;align-items:center"><img class="thumb-sm" src="${productImg(p)}" alt=""><strong>${esc(p.name)}</strong></div></td>
                <td>${catName(p.cat)}</td>
                <td><strong>${p.stock}</strong> ${p.unit}</td>
                <td>${levelBadge(p.stock)}</td>
                <td class="muted">${fmtDate(p.updatedAt)}</td>
                <td><button class="btn btn-outline btn-sm" type="button" data-stock="${p.id}">Nhập/xuất</button></td>
            </tr>`).join('') || '<tr><td colspan="6" class="muted" style="text-align:center;padding:32px">Không có dòng tồn kho.</td></tr>';

        $('#inventoryCount').textContent = `${list.length} sản phẩm`;
        renderPagination($('#inventoryPagination'), state.page, pages, (p) => { state.page = p; render(); });

        $$('[data-stock]', tbody).forEach((b) => b.addEventListener('click', () => {
            $('#stockProduct').value = b.dataset.stock;
            $('#stockType').value = 'in';
            $('#stockQty').value = 10;
            openModal('stockModal');
        }));
    }

    $('#stockProduct').innerHTML = items.map((p) => `<option value="${p.id}">${esc(p.name)}</option>`).join('');

    $('#stockForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const p = items.find((x) => x.id === Number($('#stockProduct').value));
        const qty = Number($('#stockQty').value);
        const type = $('#stockType').value;
        if (!qty || qty <= 0) { toast('Số lượng phải lớn hơn 0', 'error'); return; }
        if (type === 'out' && qty > p.stock) { toast(`Không đủ tồn kho (còn ${p.stock} ${p.unit})`, 'error'); return; }
        p.stock += type === 'in' ? qty : -qty;
        p.updatedAt = todayISO();
        toast(`${type === 'in' ? 'Nhập' : 'Xuất'} ${qty} ${p.unit} ${p.name} thành công`, 'success');
        $('#stockModal').classList.remove('open');
        render();
    });

    $('#inventorySearch').addEventListener('input', (e) => { state.q = e.target.value; state.page = 1; render(); });
    $('#inventoryFilter').addEventListener('change', (e) => { state.filter = e.target.value; state.page = 1; render(); });
    render();
}

/* =====================================================================
   ADMIN - KHUYẾN MÃI
   ===================================================================== */
function initAdminPromotions() {
    const tbody = $('#voucherTableBody');
    if (!tbody) return;
    let items = VOUCHERS.map((v) => ({ ...v }));
    const state = { q: '', status: '' };

    const badge = (s) => ({
        active: '<span class="badge badge-success">Đang chạy</span>',
        scheduled: '<span class="badge badge-info">Sắp tới</span>',
        expired: '<span class="badge badge-danger">Hết hạn</span>'
    }[s] || '<span class="badge">' + s + '</span>');

    function render() {
        let list = items;
        if (state.q) list = list.filter((v) => v.code.toLowerCase().includes(state.q.toLowerCase()));
        if (state.status) list = list.filter((v) => v.status === state.status);

        tbody.innerHTML = list.map((v) => `
            <tr>
                <td><strong>${v.code}</strong></td>
                <td>${esc(v.desc)}</td>
                <td><span class="badge badge-warning">-${v.percent}%</span></td>
                <td>${money(v.min)}</td>
                <td>${fmtDate(v.expiry)}</td>
                <td>${badge(v.status)}</td>
                <td>
                    <div class="cell-actions">
                        <button class="btn btn-outline btn-sm" type="button" data-v-edit="${v.id}">Sửa</button>
                        <button class="btn btn-ghost btn-sm text-danger" type="button" data-v-delete="${v.id}">Xóa</button>
                    </div>
                </td>
            </tr>`).join('') || '<tr><td colspan="7" class="muted" style="text-align:center;padding:32px">Không có voucher.</td></tr>';

        $$('[data-v-edit]', tbody).forEach((b) => b.addEventListener('click', () => openForm(items.find((v) => v.id === Number(b.dataset.vEdit)))));
        $$('[data-v-delete]', tbody).forEach((b) => b.addEventListener('click', () => {
            const v = items.find((x) => x.id === Number(b.dataset.vDelete));
            openConfirm(`Xóa voucher "${v.code}"?`, () => {
                items = items.filter((x) => x.id !== v.id);
                toast('Đã xóa voucher', 'success');
                render();
            });
        }));
    }

    function openForm(v) {
        $('#voucherModalTitle').textContent = v ? 'Sửa voucher' : 'Tạo voucher';
        $('#voucherId').value = v ? v.id : '';
        $('#voucherCode').value = v ? v.code : '';
        $('#voucherPercent').value = v ? v.percent : 10;
        $('#voucherMin').value = v ? v.min : 100000;
        $('#voucherExpiry').value = v ? v.expiry : '';
        $('#voucherDesc').value = v ? v.desc : '';
        openModal('voucherModal');
    }

    $('#voucherForm').addEventListener('submit', (e) => {
        e.preventDefault();
        const code = $('#voucherCode').value.trim().toUpperCase();
        const percent = Number($('#voucherPercent').value);
        const min = Number($('#voucherMin').value);
        const expiry = $('#voucherExpiry').value;
        const desc = $('#voucherDesc').value.trim() || `Giảm ${percent}% cho đơn từ ${money(min)}`;
        if (!code || !percent || !expiry) { toast('Nhập mã, % giảm và hạn dùng', 'error'); return; }
        if (items.some((v) => v.code === code && v.id !== Number($('#voucherId').value))) { toast('Mã voucher đã tồn tại', 'error'); return; }

        const id = Number($('#voucherId').value);
        if (id) {
            Object.assign(items.find((v) => v.id === id), { code, percent, min, expiry, desc });
            toast('Đã cập nhật voucher', 'success');
        } else {
            items.unshift({ id: Math.max(0, ...items.map((v) => v.id)) + 1, code, percent, min, expiry, desc, status: new Date(expiry) < new Date() ? 'expired' : 'active' });
            toast('Đã tạo voucher ' + code, 'success');
        }
        $('#voucherModal').classList.remove('open');
        render();
    });

    $$('[data-voucher-create]').forEach((b) => b.addEventListener('click', () => openForm(null)));
    $('#voucherSearch').addEventListener('input', (e) => { state.q = e.target.value; render(); });
    $('#voucherStatus').addEventListener('change', (e) => { state.status = e.target.value; render(); });
    render();
}

/* =====================================================================
   ADMIN - BÁO CÁO
   ===================================================================== */
function initAdminReports() {
    if (!$('#reportChart')) return;
    const state = { days: 7 };

    function render() {
        const data = reportData(state.days);
        const revenue = data.reduce((s, d) => s + d.revenue, 0);
        const orders = data.reduce((s, d) => s + d.orders, 0);
        const completed = data.reduce((s, d) => s + d.completed, 0);

        $('#reportRevenue').textContent = money(revenue);
        $('#reportOrders').textContent = orders;
        $('#reportAvg').textContent = money(revenue / Math.max(1, orders));
        $('#reportRate').textContent = Math.round((completed / Math.max(1, orders)) * 100) + '%';

        renderBarChart($('#reportChart'), data, 'revenue', (d) => d.date.getDate() + '/' + (d.date.getMonth() + 1));

        const byCat = [
            { name: 'Trái cây tươi', pct: 42 },
            { name: 'Trái cây nhập khẩu', pct: 31 },
            { name: 'Giỏ quà', pct: 15 },
            { name: 'Nước ép', pct: 8 },
            { name: 'Khô & hạt', pct: 4 }
        ];
        $('#reportByCategory').innerHTML = byCat.map((c) => `
            <div style="margin-bottom:14px">
                <div class="summary-row small"><span>${c.name}</span><strong>${c.pct}%</strong></div>
                <div class="progress mt-16" style="margin-top:6px"><span style="width:${c.pct}%"></span></div>
            </div>`).join('');

        $('#reportTableBody').innerHTML = data.slice().reverse().map((d) => `
            <tr>
                <td>${fmtDate(d.date)}</td>
                <td>${d.orders}</td>
                <td><strong>${money(d.revenue)}</strong></td>
                <td><span class="badge badge-success">${d.completed}</span></td>
                <td><span class="badge badge-danger">${d.cancelled}</span></td>
            </tr>`).join('');
    }

    $('#reportRange').addEventListener('change', (e) => { state.days = Number(e.target.value); render(); });
    render();
}

/* =====================================================================
   KHỞI CHẠY THEO TRANG
   ===================================================================== */
document.addEventListener('DOMContentLoaded', () => {
    updateCartBadge();
    const page = document.body.dataset.page;
    const routes = {
        home: initHome,
        shop: initShop,
        'product-detail': initProductDetail,
        cart: initCart,
        checkout: initCheckout,
        'my-orders': initMyOrders,
        'admin-dashboard': initAdminDashboard,
        'admin-products': initAdminProducts,
        'admin-categories': initAdminCategories,
        'admin-orders': initAdminOrders,
        'admin-customers': initAdminCustomers,
        'admin-inventory': initAdminInventory,
        'admin-promotions': initAdminPromotions,
        'admin-reports': initAdminReports
    };
    if (routes[page]) routes[page]();
});
