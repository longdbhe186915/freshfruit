'use strict';

/* =====================================================================
   DEMO: dữ liệu MOCK và tương tác giả, không gọi API.
   Khi backend xong: xóa thư mục js/demo/ và các thẻ <script> trỏ tới /js/demo/.
   Tiện ích chung nằm ở js/shared/ui.js (giữ lại).
   Mỗi trang khai báo <body data-page="..."> và chỉ chạy phần init của mình.
   ===================================================================== */

/* =====================================================================
   DỮ LIỆU MOCK
   ===================================================================== */
/* Sản phẩm thật, nạp từ GET /api/san-pham (đang bán). Danh mục suy ra từ chính danh sách này. */
const CATEGORIES = [];
const PRODUCTS = [];
function mapStore(x) {
    return {
        id: Number(x.id),
        name: x.ten,
        cat: String(x.danh_muc_id),
        price: Number(x.gia),
        sku: x.sku_id,
        unit: x.quy_cach,
        image: x.anh,
        desc: x.mo_ta || '',
        seasons: x.mua || [],
        status: 'active'
    };
}
function rememberCategory(p, tenDanhMuc) {
    if (!CATEGORIES.some((c) => c.id === p.cat)) CATEGORIES.push({ id: p.cat, name: tenDanhMuc });
}
const productsReady = fetch('/api/san-pham')
    .then((res) => (res.ok ? res.json() : Promise.reject(res.status)))
    .then((list) => list.forEach((x) => {
        const p = mapStore(x);
        rememberCategory(p, x.ten_danh_muc);
        PRODUCTS.push(p);
    }))
    .catch(() => toast('Không tải được danh sách sản phẩm', 'error'));

const CURRENT_CUSTOMER = 'Khách hàng';

const CUSTOMERS = [];

const ORDERS = [];

const VOUCHERS = [];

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

const productById = (id) => PRODUCTS.find((p) => String(p.id) === String(id));
const catName = (id) => CATEGORIES.find((c) => c.id === id)?.name || id;
const SEASON_LABEL = { spring: 'Xuân', summer: 'Hạ', autumn: 'Thu', winter: 'Đông' };
const currentSeason = () => {
    const m = new Date().getMonth() + 1;
    return m <= 3 ? 'spring' : m <= 6 ? 'summer' : m <= 9 ? 'autumn' : 'winter';
};
const productImg = (p) => p.image ? esc(p.image) : '/images/tao.jpg';

/* =====================================================================
   GIỎ HÀNG: lưu trong DB (bảng carts, cart_items), JS chỉ gọi API.
   Thêm vào giỏ: POST /api/gio-hang/dong {sku_id, so_luong}. Số trên biểu tượng giỏ: GET /api/gio-hang.
   ===================================================================== */
async function updateCartBadge() {
    if (document.getElementById('loginModal')) return; // chưa đăng nhập thì chưa có giỏ
    const res = await fetch('/api/gio-hang').catch(() => null);
    if (!res || !res.ok) return;
    const n = (await res.json()).reduce((sum, l) => sum + l.so_luong, 0);
    $$('[data-cart-count]').forEach((el) => {
        el.textContent = n;
        el.hidden = !n;
    });
}

async function addToCart(id, qty = 1) {
    // #loginModal chỉ có khi chưa đăng nhập: mời đăng nhập, không thêm vào giỏ.
    if (document.getElementById('loginModal')) return openModal('loginModal');
    const p = productById(id);
    if (!p) return;
    try {
        await postJson('/api/gio-hang/dong', { sku_id: p.sku, so_luong: qty });
        updateCartBadge();
        toast(`Đã thêm ${p.name} vào giỏ hàng`, 'success');
    } catch (err) {
        toast(err.message, 'error');
    }
}

/* =====================================================================
   TRANG CHỦ
   ===================================================================== */
function productCard(p) {
    return `
    <article class="card product-card">
        <a href="/san-pham/${p.id}" class="thumb"><img src="${productImg(p)}" alt="${esc(p.name)}" loading="lazy"></a>
        <div class="body">
            <div class="small muted">${esc(catName(p.cat))}${(p.seasons || []).length ? ' · ' + p.seasons.map((s) => SEASON_LABEL[s] || s).join(', ') : ''}</div>
            <h3><a href="/san-pham/${p.id}" class="link-plain">${esc(p.name)}</a></h3>
            <div class="foot">
                <span class="price">${money(p.price)} <small>/${esc(p.unit)}</small></span>
                <button class="btn btn-primary btn-sm" type="button" data-add="${p.id}" aria-label="Thêm ${esc(p.name)} vào giỏ">+</button>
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
    const tiles = $('[data-category-tiles]');
    if (tiles) tiles.innerHTML = CATEGORIES.map((c) => {
        const first = PRODUCTS.find((p) => p.cat === c.id);
        return `<a class="category-tile" href="/san-pham?cat=${c.id}"><img src="${productImg(first)}" alt=""><span>${esc(c.name)}</span></a>`;
    }).join('');
    const grid = $('[data-featured-products]');
    if (grid) {
        const season = currentSeason();
        const inSeason = PRODUCTS.filter((p) => (p.seasons || []).includes(season));
        grid.innerHTML = (inSeason.length ? inSeason : PRODUCTS).slice(0, 12).map(productCard).join('');
    }
    bindAddButtons();
}

/* =====================================================================
   DANH SÁCH SẢN PHẨM (Customer)
   ===================================================================== */
function initShop() {
    const grid = $('#shopGrid');
    if (!grid) return;
    const params = new URLSearchParams(location.search);
    const state = { q: params.get('q') || '', cat: params.get('cat') || '', season: params.get('mua') || '', sort: 'default', page: 1 };
    const pageSize = 8;

    const search = $('#shopSearch');
    const category = $('#shopCategory');
    const season = $('#shopSeason');
    const sort = $('#shopSort');
    CATEGORIES.forEach((c) => category.add(new Option(c.name, c.id)));
    search.value = state.q;
    category.value = state.cat;
    if (season) season.value = state.season;

    function filtered() {
        let list = [...PRODUCTS];
        if (state.q) list = list.filter((p) => p.name.toLowerCase().includes(state.q.toLowerCase()));
        if (state.cat) list = list.filter((p) => p.cat === state.cat);
        if (state.season) list = list.filter((p) => {
            const seasons = p.seasons || [];
            return !seasons.length || seasons.includes(state.season);
        });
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
    if (season) season.addEventListener('change', () => { state.season = season.value; state.page = 1; render(); });
    sort.addEventListener('change', () => { state.sort = sort.value; state.page = 1; render(); });
    render();
}

/* =====================================================================
   CHI TIẾT SẢN PHẨM
   ===================================================================== */
async function initProductDetail() {
    const root = $('#detailRoot');
    if (!root) return;
    const id = Number(document.body.dataset.productId || location.pathname.split('/').pop());
    let p = productById(id);
    if (!p && Number.isFinite(id)) {
        const res = await fetch('/api/san-pham/' + id).catch(() => null);
        if (res && res.ok) {
            const x = await res.json();
            p = mapStore(x);
            rememberCategory(p, x.ten_danh_muc);
            if (!productById(p.id)) PRODUCTS.push(p);
        }
    }
    if (!p) { root.innerHTML = '<p class="muted">Sản phẩm không còn bán.</p>'; return; }

    $('#detailImage').src = productImg(p);
    $('#detailImage').alt = p.name;
    $('#detailCategory').textContent = catName(p.cat);
    $('#detailName').textContent = p.name;
    $('#detailMeta').textContent = `Mã SP${String(p.id).padStart(3, '0')}`;
    $('#detailPrice').innerHTML = `${money(p.price)} <small>/${esc(p.unit)}</small>`;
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
   ADMIN - DASHBOARD
   ===================================================================== */
function reportData(days) {
    // Chưa có API báo cáo: mọi số bằng 0.
    return Array.from({ length: days }, (_, i) => {
        const date = new Date();
        date.setDate(date.getDate() - (days - 1 - i));
        return { date, orders: 0, revenue: 0, completed: 0, cancelled: 0 };
    });
}

function renderBarChart(el, data, valueKey, labelFn) {
    if (!el) return;
    const max = Math.max(...data.map((d) => d[valueKey]), 1);
    el.innerHTML = data.map((d) => `
        <div class="bar" title="${labelFn(d)}: ${money(d[valueKey])}">
            <div class="fill" data-height="${Math.max(6, (d[valueKey] / max) * 100)}"></div>
            <div class="cap">${labelFn(d)}</div>
        </div>`).join('');
}

function initAdminDashboard() {
    const data = reportData(7);
    renderBarChart($('[data-bar-chart]'), data, 'revenue', (d) => d.date.getDate() + '/' + (d.date.getMonth() + 1));

    // Bán chạy và tồn thấp cần đơn hàng và kho thật, chưa có API.
    $('[data-best-sellers]').innerHTML = '<p class="muted">Chưa có dữ liệu.</p>';

    $('[data-recent-orders]').innerHTML = ORDERS.slice(0, 5).map((o) => `
        <tr><td><strong>${o.code}</strong></td><td>${esc(o.customer)}</td><td>${money(o.total)}</td><td>${statusBadge(o.status)}</td></tr>`).join('');

    $('[data-low-stock]').innerHTML = '<p class="muted">Chưa có dữ liệu.</p>';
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
            </tr>`).join('') || '<tr><td colspan="6" class="muted table-empty">Không có đơn hàng.</td></tr>';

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
                <div class="summary-row"><span>Địa chỉ</span><span class="ta-right">${esc(o.address)}</span></div>
            </div>
            <table class="data-table mt-16">
                <thead><tr><th>Sản phẩm</th><th>SL</th><th>Đơn giá</th><th>Thành tiền</th></tr></thead>
                <tbody>${o.items.map((i) => `<tr><td>${esc(i.name)}</td><td>${i.qty}</td><td>${money(i.price)}</td><td>${money(i.price * i.qty)}</td></tr>`).join('')}</tbody>
            </table>
            <div class="summary-row total mt-16"><span>Tổng cộng</span><span>${money(o.total)}</span></div>`;

        $('#adminOrderActions').innerHTML = `
            <select class="select w-auto mr-auto" id="orderStatusSelect">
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
                <td><div class="row"><span class="avatar avatar-sm">${initials(c.name)}</span><strong>${esc(c.name)}</strong></div></td>
                <td><div>${esc(c.email)}</div><div class="small muted">${c.phone}</div></td>
                <td>${c.orders}</td>
                <td>${money(c.spent)}</td>
                <td><span class="badge ${c.rank === 'Kim cương' ? 'badge-success' : c.rank === 'Vàng' ? 'badge-warning' : 'badge-info'}">${c.rank}</span></td>
                <td><button class="btn btn-outline btn-sm" type="button" data-customer="${c.id}">Chi tiết</button></td>
            </tr>`).join('') || '<tr><td colspan="6" class="muted table-empty">Không có khách hàng.</td></tr>';

        $('#customerCount').textContent = `${list.length} khách hàng`;
        renderPagination($('#customerPagination'), state.page, pages, (p) => { state.page = p; render(); });

        $$('[data-customer]', tbody).forEach((b) => b.addEventListener('click', () => {
            const c = CUSTOMERS.find((x) => x.id === Number(b.dataset.customer));
            $('#customerModalBody').innerHTML = `
                <div class="row row-lg mb-16">
                    <span class="avatar">${initials(c.name)}</span>
                    <div><h3 class="m-0">${esc(c.name)}</h3><div class="small muted">Thành viên từ ${fmtDate(c.joined)}</div></div>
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
            </tr>`).join('') || '<tr><td colspan="7" class="muted table-empty">Không có voucher.</td></tr>';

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
            <div class="mb-16">
                <div class="summary-row small"><span>${c.name}</span><strong>${c.pct}%</strong></div>
                <div class="progress mt-8"><span data-width="${c.pct}"></span></div>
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
document.addEventListener('DOMContentLoaded', async () => {
    updateCartBadge();
    await productsReady;
    const page = document.body.dataset.page;
    const routes = {
        home: initHome,
        shop: initShop,
        'product-detail': initProductDetail,
        // Luồng chung: trang tải xong -> đọc <body data-page> -> gọi đúng hàm init -> init đọc mock, render, gắn sự kiện.
        'admin-dashboard': initAdminDashboard,
        'admin-orders': initAdminOrders,
        'admin-customers': initAdminCustomers,
        'admin-promotions': initAdminPromotions,
        'admin-reports': initAdminReports
    };
    if (routes[page]) await routes[page]();
});
