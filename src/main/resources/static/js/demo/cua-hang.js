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
/* Sản phẩm thật, nạp theo nhu cầu từng màn từ /api/trang-chu hoặc /api/san-pham. */
const CATEGORIES = [];
const PRODUCTS = [];
const LOW_STOCK_THRESHOLD = 5;

function mapStore(x) {
    const rawVariants = Array.isArray(x.bien_the) && x.bien_the.length
        ? x.bien_the
        : (x.sku_id != null ? [{
            sku_id: x.sku_id,
            quy_cach: x.quy_cach,
            gia: x.gia,
            ton_kha_dung: x.ton_kha_dung ?? null
        }] : []);
    const variants = rawVariants.map((v) => ({
        sku_id: Number(v.sku_id),
        unit: v.quy_cach || (Number(v.sku_id) === Number(x.sku_id) ? x.quy_cach : '') || '',
        original: v.gia_goc == null ? null : Number(v.gia_goc),
        until: Date.parse(v.ket_thuc_khuyen_mai),
        get price() {
            if (this.original != null && this.until <= Date.now()) return this.original;
            return Number(v.gia ?? (Number(v.sku_id) === Number(x.sku_id) ? x.gia : 0));
        },
        stock: v.ton_kha_dung == null && v.so_luong_con_ban == null ? null : Number(v.ton_kha_dung ?? v.so_luong_con_ban)
    }));
    return {
        id: Number(x.id),
        name: x.ten,
        cat: String(x.danh_muc_id),
        catName: x.ten_danh_muc || '',
        get price() { return variants.find(v => v.sku_id === this.sku)?.price ?? Number(x.gia); },
        sku: x.sku_id != null ? Number(x.sku_id) : null,
        unit: x.quy_cach || '',
        image: x.anh || null,
        desc: x.mo_ta || '',
        seasons: Array.isArray(x.mua) ? x.mua : [],
        soldOut: x.het_hang,
        variants,
        status: 'active'
    };
}
function rememberCategory(p, tenDanhMuc) {
    if (!CATEGORIES.some((c) => c.id === p.cat)) CATEGORIES.push({ id: p.cat, name: tenDanhMuc || p.catName || p.cat });
}
function upsertProduct(p) {
    const idx = PRODUCTS.findIndex((item) => item.id === p.id);
    if (idx >= 0) PRODUCTS[idx] = p;
    else PRODUCTS.push(p);
    rememberCategory(p, p.catName);
}
// Dùng chung cả lần tải đang chờ giữa thanh tìm kiếm và danh sách sản phẩm.
let productsReady;
function loadProducts() {
    productsReady ??= fetch('/api/san-pham')
        .then((res) => {
            if (!res.ok) throw new Error(res.status);
            return res.json();
        })
        .then((list) => {
            list.forEach((x) => upsertProduct(mapStore(x)));
            return PRODUCTS;
        })
        .catch(() => {
            productsReady = null;
            return null;
        });
    return productsReady;
}

const CURRENT_CUSTOMER = 'Khách hàng';

const CUSTOMERS = [];

const ORDERS = [];

const VOUCHERS = [];

const STATUS = {
    delivery_failed: { label: 'Giao thất bại, đã nhận hàng hoàn', badge: 'danger' },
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
    const month = new Date().getMonth() + 1;
    return month <= 3 ? 'spring' : month <= 6 ? 'summer' : month <= 9 ? 'autumn' : 'winter';
};
function thumbMarkup(src, alt, fallbackTitle, extraClass = '', lazy = true, width = 400, height = 400) {
    if (!src) {
        return `<div class="thumb-fallback${extraClass ? ' ' + extraClass : ''}"><span>${esc(fallbackTitle || alt)}</span><small>Chưa có ảnh</small></div>`;
    }
    return `<img src="${esc(src)}" alt="${esc(alt)}" width="${width}" height="${height}"${lazy ? ' loading="lazy"' : ''} decoding="async">`;
}
document.addEventListener('error', (e) => {
    const img = e.target;
    if (!(img instanceof HTMLImageElement) || img.dataset.fallbackApplied) return;
    img.dataset.fallbackApplied = '1';
    const host = img.closest('.thumb, .detail-gallery, .home-cat-thumb, .search-result-thumb, .home-spotlight-thumb');
    if (host) {
        host.innerHTML = `<div class="thumb-fallback"><span>${esc(img.alt || 'FreshFruit')}</span><small>Ảnh tạm thời lỗi</small></div>`;
    } else {
        img.hidden = true;
    }
}, true);

/* =====================================================================
   GIỎ HÀNG: lưu trong DB (bảng carts, cart_items), JS chỉ gọi API.
   Thêm vào giỏ: POST /api/gio-hang/dong {sku_id, so_luong}. Số trên biểu tượng giỏ: GET /api/gio-hang (.dong).
   Khách chưa đăng nhập dùng giỏ tạm (cookie ff_guest), cùng API.
   ===================================================================== */
async function updateCartBadge(bump = false) {
    if (!$$('[data-cart-count]').length) return; // trang không có giỏ
    const res = await fetch('/api/gio-hang').catch(() => null);
    const ct = res?.headers.get('Content-Type') || '';
    if (!res || !res.ok || !ct.includes('application/json')) return;
    const n = (await res.json()).dong.reduce((sum, l) => sum + l.so_luong, 0);
    $$('[data-cart-count]').forEach((el) => {
        el.textContent = n;
        el.hidden = !n;
        if (!bump) return;
        // Vừa thêm vào giỏ: chạy lại hiệu ứng nảy (main.css .cart-count.is-bump); đọc offsetWidth để trình duyệt chạy lại từ đầu.
        el.classList.remove('is-bump');
        void el.offsetWidth;
        el.classList.add('is-bump');
    });
}

function stockBadgeMeta(stock) {
    if (stock === null || stock === undefined) {
        return { cls: 'is-unknown', text: 'Đang cập nhật tồn kho' };
    }
    if (stock <= 0) {
        return { cls: 'is-out', text: 'Hết hàng' };
    }
    if (stock <= LOW_STOCK_THRESHOLD) {
        return { cls: 'is-low', text: `Sắp hết · còn ${num(stock)} gói` };
    }
    return { cls: 'is-in', text: `Còn ${num(stock)} gói` };
}

function selectedVariantOf(p, skuId) {
    if (!p || !Array.isArray(p.variants) || !p.variants.length) return null;
    if (skuId == null || skuId === '') return p.variants.length === 1 ? p.variants[0] : null;
    return p.variants.find((v) => String(v.sku_id) === String(skuId)) || null;
}

async function refreshSingleProduct(id) {
    const res = await fetch('/api/san-pham/' + encodeURIComponent(id)).catch(() => null);
    if (!res || !res.ok) return null;
    const mapped = mapStore(await res.json());
    upsertProduct(mapped);
    return mapped;
}

async function addToCartSku(skuId, name, qty = 1) {
    await postJson('/api/gio-hang/dong', { sku_id: Number(skuId), so_luong: qty });
    await updateCartBadge(true);
    toast(`Đã thêm ${name} vào giỏ hàng`, 'success');
}

async function addToCart(id, qty = 1) {
    const p = productById(id);
    if (!p) return;
    const v = selectedVariantOf(p, p.variants.length === 1 ? p.variants[0].sku_id : p.sku);
    if (!v) return;
    try {
        await addToCartSku(v.sku_id, p.name, qty);
    } catch (err) {
        toast(err.message, 'error');
    }
}

/* =====================================================================
   TÌM KIẾM NHANH TRÊN HEADER
   ===================================================================== */
function initHeaderSearch() {
    const input = $('#headerSearchInput');
    const clearBtn = $('[data-search-clear]');
    const panel = $('#headerSearchResults');
    const wrap = $('.header-search-wrap');
    if (!input || !wrap || !panel) return;

    const params = new URLSearchParams(location.search);
    if (params.get('q') && !input.value) input.value = params.get('q');

    const syncClear = () => {
        if (clearBtn) clearBtn.hidden = !input.value.trim();
    };
    syncClear();

    let seq = 0;

    async function runSearch() {
        syncClear();
        const q = input.value.trim();
        const current = ++seq;
        panel.hidden = false;
        if (!productsReady) panel.innerHTML = '<div class="search-result-empty small muted">Đang tải sản phẩm...</div>';
        const products = await loadProducts();
        if (current !== seq) return;
        if (!products) {
            panel.innerHTML = '<div class="search-result-empty"><span class="small text-danger">Không tìm kiếm được lúc này.</span><button class="btn btn-outline btn-sm" type="button" data-search-retry>Thử lại</button></div>';
            return;
        }
        if (!products.length) {
            panel.innerHTML = '<div class="search-result-empty small muted">Chưa có sản phẩm.</div>';
            return;
        }
        const limit = 5;
        const key = boDau(q);
        const rows = products.filter((p) => khopTuKhoa(p.name, q) || (q.length >= 2 && khopTuKhoa(p.catName, q)));
        if (q) {
            const rank = (p) => boDau(p.name).startsWith(key) ? 0 : khopTuKhoa(p.name, q) ? 1 : 2;
            rows.sort((a, b) => rank(a) - rank(b) || a.name.localeCompare(b.name, 'vi'));
        } else {
            // Chỉ xáo trộn bản sao để giữ nguyên thứ tự trên trang sản phẩm.
            for (let i = 0; i < Math.min(limit, rows.length); i++) {
                const j = i + Math.floor(Math.random() * (rows.length - i));
                [rows[i], rows[j]] = [rows[j], rows[i]];
            }
        }
        if (!rows.length) {
            panel.innerHTML = `<div class="search-result-empty">
                <span class="small muted">Không tìm thấy sản phẩm cho "<strong>${esc(q)}</strong>".</span>
                <div class="row row-wrap">
                    <button class="btn btn-outline btn-sm" type="button" data-search-reset>Xóa từ khóa</button>
                    <a class="btn btn-ghost btn-sm" href="/san-pham">Xem tất cả sản phẩm</a>
                </div>
            </div>`;
            return;
        }
        const items = rows.slice(0, limit).map((p) => {
            const v = p.variants[0];
            const priceText = v ? `${money(v.price)} / ${esc(v.unit)}` : `${money(p.price)} / ${esc(p.unit)}`;
            const st = v ? stockBadgeMeta(v.stock) : stockBadgeMeta(null);
            return `<a class="search-result-item" href="/san-pham/${p.id}">
                <span class="search-result-thumb">${thumbMarkup(p.image, p.name, p.name, '', false)}</span>
                <span class="search-result-info">
                    <strong>${esc(p.name)}</strong>
                    <span class="search-result-meta">${esc(p.catName || catName(p.cat))} · ${priceText} · ${esc(st.text)}</span>
                </span>
            </a>`;
        }).join('');
        panel.innerHTML = q
            ? items + `<div class="search-result-foot"><span class="muted">${num(rows.length)} kết quả</span><a class="link-more" href="/san-pham?q=${encodeURIComponent(q)}">Xem toàn bộ kết quả</a></div>`
            : '<div class="search-result-foot"><strong>Gợi ý cho bạn</strong><a class="link-more" href="/san-pham">Xem tất cả</a></div>' + items;
        panel.scrollTop = 0;
    }

    function closeSearch() {
        seq++;
        panel.hidden = true;
    }

    function clearSearch() {
        input.value = '';
        input.focus();
        return runSearch();
    }

    input.addEventListener('focus', runSearch);
    input.addEventListener('click', () => { if (panel.hidden) return runSearch(); });
    input.addEventListener('input', runSearch);
    clearBtn?.addEventListener('click', clearSearch);
    panel.addEventListener('click', (e) => {
        if (e.target.closest('[data-search-retry]')) return runSearch();
        if (e.target.closest('[data-search-reset]')) return clearSearch();
    });
    wrap.addEventListener('focusout', (e) => {
        if (e.relatedTarget && !wrap.contains(e.relatedTarget)) closeSearch();
    });
    document.addEventListener('click', (e) => {
        if (!e.composedPath().includes(wrap)) closeSearch();
    });
    wrap.addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && !panel.hidden) {
            e.preventDefault();
            input.focus();
            closeSearch();
        }
    });
}

/* =====================================================================
   THẺ SẢN PHẨM + BIẾN THỂ + TỒN KHẢ DỤNG
   ===================================================================== */
const saleHour = new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
});
const saleDate = new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh', day: '2-digit', month: '2-digit', year: 'numeric'
});
const onSale = (v) => v?.original != null && v.until > Date.now();
let saleTimeout;
let scheduledEnd = Infinity;
let nextOfferEnd = Infinity;

function saleMarkup(v) {
    scheduleSaleExpiry(v.until);
    return `<span class="sale-price"><strong>${money(v.price)}</strong><s>${money(v.original)}</s>
        <time data-sale-end="${v.until}" data-original="${v.original}" datetime="${new Date(v.until).toISOString()}">Đến hết ${saleHour.format(v.until)} ngày ${saleDate.format(v.until)}</time></span>`;
}

// Chỉ hẹn một lần cho mốc gần nhất, kể cả khi nhiều thẻ cùng giảm giá.
function scheduleSaleExpiry(end) {
    if (end >= scheduledEnd) return;
    clearTimeout(saleTimeout);
    scheduledEnd = end;
    saleTimeout = setTimeout(expireSales, Math.min(end - Date.now(), 2147483647));
}

function expireSales() {
    scheduledEnd = Infinity;
    const now = Date.now();
    let nextEnd = Infinity;
    for (const label of $$('[data-sale-end]')) {
        const end = Number(label.dataset.saleEnd);
        if (now < end) nextEnd = Math.min(nextEnd, end);
        else label.parentElement.textContent = money(Number(label.dataset.original));
    }
    if (now >= nextOfferEnd) renderPromotions();
    scheduleSaleExpiry(Math.min(nextEnd, nextOfferEnd));
}

let promotionProducts = [];
function renderPromotions() {
    const grid = $('[data-promotion-products]');
    if (!grid) return;
    const cards = [];
    nextOfferEnd = Infinity;
    for (const product of promotionProducts) {
        const offer = product.variants.find(onSale);
        if (!offer) continue;
        nextOfferEnd = Math.min(nextOfferEnd, offer.until);
        cards.push(productCard(product, offer.sku_id));
    }
    $('#home-promotions').hidden = !cards.length;
    grid.innerHTML = cards.join('');
    bindProductGrid(grid);
}

function upcomingCard(v) {
    const start = Date.parse(v.bat_dau);
    const href = '/san-pham/' + Number(v.san_pham_id) + '?sku=' + Number(v.sku_id);
    return `<article class="card product-card">
        <a class="thumb" href="${href}">${thumbMarkup(v.anh, v.ten, v.ten)}</a>
        <div class="body">
            <div class="product-cat">${esc(v.quy_cach)}</div>
            <h3><a class="link-plain" href="${href}">${esc(v.ten)}</a></h3>
            <div class="muted small">Giá hiện tại ${money(v.gia)}</div>
            <div class="foot">
                <div class="sale-price">Giá dự kiến <strong>${money(v.gia_du_kien)}</strong>
                    <time datetime="${esc(v.bat_dau)}">Bắt đầu lúc ${saleHour.format(start)} ngày ${saleDate.format(start)}</time>
                </div>
            </div>
        </div>
    </article>`;
}

function cardPrice(p, chosen) {
    const variant = chosen || selectedVariantOf(p, p.sku);
    const prefix = !chosen && p.variants.length > 1 ? 'Từ ' : '';
    const label = onSale(variant) ? saleMarkup(variant) : money(chosen ? chosen.price : p.price);
    return `<span class="price">${prefix}${label}</span><span class="product-unit">/ ${esc(chosen ? chosen.unit : p.unit)}</span>`;
}

function productLink(p, chosen) {
    return '/san-pham/' + p.id + (chosen && p.variants.length > 1 ? '?sku=' + chosen.sku_id : '');
}

function productCard(p, selectedSku = null) {
    const multi = p.variants.length > 1;
    const chosen = selectedVariantOf(p, selectedSku ?? (multi ? null : p.variants[0]?.sku_id));
    const displayUnit = chosen ? chosen.unit : p.unit;
    const stockMeta = chosen ? stockBadgeMeta(chosen.stock) : { cls: 'is-prompt', text: 'Chọn quy cách để xem tồn kho' };
    const outOfStock = chosen && chosen.stock !== null && chosen.stock <= 0;
    const btnDisabled = !chosen || outOfStock;
    const btnLabel = !chosen ? 'Chọn quy cách' : (outOfStock ? 'Hết hàng' : 'Thêm vào giỏ');
    const seasonText = (p.seasons || []).length ? ' · Vụ ' + p.seasons.map((s) => esc(SEASON_LABEL[s] || s)).join(', ') : '';
    const variantHtml = multi
        ? `<div class="variant-pills" role="radiogroup" aria-label="Chọn quy cách cho ${esc(p.name)}">
            ${p.variants.map((v) => {
                const isSelected = chosen && chosen.sku_id === v.sku_id;
                const isOut = v.stock !== null && v.stock <= 0;
                return `<button type="button" class="variant-pill${isSelected ? ' active' : ''}${isOut ? ' is-out' : ''}" data-variant-sku="${v.sku_id}" role="radio" aria-checked="${isSelected ? 'true' : 'false'}">${esc(v.unit)}</button>`;
            }).join('')}
        </div>
        <div class="product-spec-row"><span class="stock-badge ${stockMeta.cls}" data-stock-badge>${esc(stockMeta.text)}</span></div>`
        : `<div class="product-spec-row"><span class="variant-single">Quy cách: ${esc(displayUnit)}</span><span class="stock-badge ${stockMeta.cls}" data-stock-badge>${esc(stockMeta.text)}</span></div>`;

    return `
    <article class="card product-card" data-product-card="${p.id}" data-selected-sku="${chosen ? chosen.sku_id : ''}">
        <a href="${productLink(p, chosen)}" class="thumb">${thumbMarkup(p.image, p.name, p.name)}</a>
        <div class="body">
            <div class="product-cat">${esc(p.catName || catName(p.cat))}${seasonText}</div>
            <h3><a href="${productLink(p, chosen)}" class="link-plain">${esc(p.name)}</a></h3>
            ${variantHtml}
            <div class="foot">
                <div class="price-row" data-price-row>${cardPrice(p, chosen)}</div>
                <button class="btn btn-primary btn-sm" type="button" data-add-card="${p.id}" ${btnDisabled ? 'disabled' : ''}>${btnLabel}</button>
                <div class="card-feedback" data-card-feedback aria-live="polite" hidden></div>
            </div>
        </div>
    </article>`;
}

function syncProductCard(card, p, feedback = null) {
    const sku = card.dataset.selectedSku || null;
    const multi = p.variants.length > 1;
    const chosen = selectedVariantOf(p, sku);
    card.querySelectorAll('a.thumb, a.link-plain').forEach((link) => { link.href = productLink(p, chosen); });
    card.querySelectorAll('[data-variant-sku]').forEach((pill) => {
        const match = chosen && String(chosen.sku_id) === String(pill.dataset.variantSku);
        pill.classList.toggle('active', Boolean(match));
        pill.setAttribute('aria-checked', match ? 'true' : 'false');
        const v = p.variants.find((item) => String(item.sku_id) === String(pill.dataset.variantSku));
        if (v) pill.classList.toggle('is-out', v.stock !== null && v.stock <= 0);
    });
    const stockBadge = $('[data-stock-badge]', card);
    const meta = chosen ? stockBadgeMeta(chosen.stock) : { cls: 'is-prompt', text: 'Chọn quy cách để xem tồn kho' };
    if (stockBadge) {
        stockBadge.className = `stock-badge ${meta.cls}`;
        stockBadge.textContent = meta.text;
    }
    const priceRow = $('[data-price-row]', card);
    if (priceRow) priceRow.innerHTML = cardPrice(p, chosen);
    const btn = $('[data-add-card]', card);
    if (btn) {
        const out = chosen && chosen.stock !== null && chosen.stock <= 0;
        btn.disabled = !chosen || out;
        btn.textContent = !chosen ? 'Chọn quy cách' : (out ? 'Hết hàng' : 'Thêm vào giỏ');
    }
    const fb = $('[data-card-feedback]', card);
    if (fb) {
        if (!feedback) {
            fb.hidden = true;
            fb.textContent = '';
            fb.className = 'card-feedback';
            fb.removeAttribute('role');
        } else {
            fb.hidden = false;
            fb.textContent = feedback.message;
            fb.className = `card-feedback ${feedback.type === 'error' ? 'is-error' : 'is-success'}`;
            if (feedback.type === 'error') fb.setAttribute('role', 'alert');
            else fb.removeAttribute('role');
        }
    }
}

function bindProductGrid(root = document) {
    if (!root || root.dataset.productGridBound) return;
    root.dataset.productGridBound = '1';
    root.addEventListener('click', async (e) => {
        const pill = e.target.closest('[data-variant-sku]');
        if (pill) {
            const card = pill.closest('[data-product-card]');
            const p = card ? productById(card.dataset.productCard) : null;
            if (!card || !p) return;
            card.dataset.selectedSku = pill.dataset.variantSku;
            syncProductCard(card, p);
            return;
        }
        const addBtn = e.target.closest('[data-add-card]');
        if (!addBtn) return;
        const card = addBtn.closest('[data-product-card]');
        const p = card ? productById(card.dataset.productCard) : null;
        if (!card || !p) return;
        const chosen = selectedVariantOf(p, card.dataset.selectedSku || null);
        if (!chosen) {
            syncProductCard(card, p, { type: 'error', message: 'Chọn quy cách trước khi thêm vào giỏ.' });
            card.querySelector('[data-variant-sku]')?.focus();
            return;
        }
        if (addBtn.disabled) return;
        addBtn.disabled = true;
        addBtn.textContent = 'Đang thêm...';
        try {
            await addToCartSku(chosen.sku_id, p.name, 1);
            syncProductCard(card, p, { type: 'success', message: `Đã thêm ${chosen.unit} vào giỏ.` });
        } catch (err) {
            const updated = await refreshSingleProduct(p.id);
            syncProductCard(card, updated || p, { type: 'error', message: err.message || 'Không thêm được vào giỏ.' });
        }
    });
}

/* =====================================================================
   TRANG CHỦ
   ===================================================================== */
function homeSkeletonCards(count = 4) {
    return Array.from({ length: count }, () => `
        <div class="skeleton-card" aria-hidden="true">
            <div class="skeleton-thumb"></div>
            <div class="skeleton-body"><div class="skeleton-line"></div><div class="skeleton-line short"></div></div>
        </div>`).join('');
}

function categorySummaryDesc(name) {
    const clean = String(name || '').trim().toLowerCase();
    if (clean.includes('nội địa')) return 'Đặc sản trái cây tươi từ các vùng trồng trong nước';
    if (clean.includes('nhập khẩu')) return 'Táo, nho, cherry, cam, kiwi tuyển chọn theo mùa';
    return 'Các mặt hàng đang mở bán thuộc nhóm này';
}

async function initHome() {
    const tiles = $('[data-category-tiles]');
    const grid = $('[data-featured-products]');
    const filterHost = $('[data-home-filters]');
    const viewAllLink = $('[data-featured-view-all]');
    const subtitleEl = $('[data-featured-subtitle]');
    const featuredSection = $('#home-featured');
    const catSection = $('#home-categories');
    const seasonPicker = $('[data-season-picker]');
    const spotlightSection = $('#home-season-spotlight');
    const spotlightGrid = $('[data-season-spotlight]');
    const seasonHeading = $('[data-season-heading]');
    const seasonLead = $('[data-season-lead]');
    const seasonCta = $('[data-season-cta]');
    const activeSeason = currentSeason();
    const state = { key: 'all', catId: '', season: '' };
    let seq = 0;
    let startTimer;

    function renderUpcoming(items) {
        clearTimeout(startTimer);
        $('#home-upcoming').hidden = !items.length;
        $('[data-upcoming-products]').innerHTML = items.map(upcomingCard).join('');
        if (!items.length) return;
        const start = Date.parse(items[0].bat_dau);
        function refreshAtStart() {
            const delay = start - Date.now();
            if (delay > 0) startTimer = setTimeout(refreshAtStart, Math.min(delay, 2147483647));
            else {
                $('#home-upcoming').hidden = true;
                return loadHomeGroup(true);
            }
        }
        startTimer = setTimeout(refreshAtStart, Math.max(1000, Math.min(start - Date.now(), 2147483647)));
    }

    // Đánh dấu mùa hiện tại trên khối chọn nhanh 4 mùa vụ.
    $$('[data-season-now]').forEach((badge) => {
        badge.hidden = badge.dataset.seasonNow !== activeSeason;
    });

    function buildHomeUrl() {
        const params = new URLSearchParams();
        if (state.catId) params.set('danhMucId', state.catId);
        if (state.season) params.set('mua', state.season);
        const qs = params.toString();
        return qs ? `/api/trang-chu?${qs}` : '/api/trang-chu';
    }

    function syncFilterControls() {
        if (viewAllLink) {
            if (state.catId) viewAllLink.href = `/san-pham?cat=${encodeURIComponent(state.catId)}`;
            else if (state.season) viewAllLink.href = `/san-pham?mua=${encodeURIComponent(state.season)}`;
            else viewAllLink.href = '/san-pham';
        }
        if (subtitleEl) {
            if (state.catId) subtitleEl.textContent = `Đang xem nhóm: ${catName(state.catId)}`;
            else if (state.season) subtitleEl.textContent = `Đang lọc trái cây phù hợp vụ ${SEASON_LABEL[state.season] || state.season}`;
            else subtitleEl.textContent = `Ưu tiên sản phẩm còn hàng và phù hợp vụ ${SEASON_LABEL[activeSeason] || 'hiện tại'}`;
        }
        if (filterHost) {
            filterHost.querySelectorAll('[data-filter-key]').forEach((btn) => {
                const active = btn.dataset.filterKey === state.key;
                btn.classList.toggle('active', active);
                btn.setAttribute('aria-selected', active ? 'true' : 'false');
            });
        }
        if (seasonPicker) {
            seasonPicker.querySelectorAll('[data-season-pick]').forEach((tile) => {
                const active = state.season && tile.dataset.seasonPick === state.season;
                tile.classList.toggle('active', Boolean(active));
                tile.setAttribute('aria-pressed', active ? 'true' : 'false');
            });
        }
    }

    function renderFilterTabs(categories) {
        if (!filterHost) return;
        const tabs = [
            { key: 'all', label: 'Nổi bật', catId: '', season: '' },
            { key: 'season', label: `Vụ ${SEASON_LABEL[activeSeason] || 'hiện tại'}`, catId: '', season: activeSeason },
            ...categories.map((c) => ({ key: `cat-${c.id}`, label: c.ten, catId: String(c.id), season: '' }))
        ];
        filterHost.innerHTML = tabs.map((t) => `
            <button type="button" class="home-filter-tab${state.key === t.key ? ' active' : ''}"
                    role="tab" aria-selected="${state.key === t.key ? 'true' : 'false'}"
                    data-filter-key="${esc(t.key)}" data-filter-cat="${esc(t.catId)}" data-filter-season="${esc(t.season)}">${esc(t.label)}</button>`).join('');
        filterHost.hidden = !categories.length;
    }

    function renderSeasonSpotlight(featured) {
        if (spotlightSection && spotlightGrid) {
            const inSeason = featured.filter((p) => (p.seasons || []).includes(activeSeason));
            const picks = (inSeason.length ? inSeason : featured).slice(0, 3);
            if (!picks.length) {
                spotlightSection.hidden = true;
                return;
            }
            const sLabel = SEASON_LABEL[activeSeason] || 'hiện tại';
            if (seasonHeading) seasonHeading.textContent = `Đang vào mùa — Vụ ${sLabel}`;
            if (seasonLead) seasonLead.textContent = `Gợi ý các loại trái cây đúng vụ ${sLabel} đang sẵn hàng tại cửa hàng`;
            if (seasonCta) seasonCta.href = `/san-pham?mua=${encodeURIComponent(activeSeason)}`;
            spotlightGrid.innerHTML = picks.map((p) => `
                <a class="home-spotlight-card" href="/san-pham/${p.id}">
                    <span class="home-spotlight-thumb">${thumbMarkup(p.image, p.name, p.name, '', false, 208, 208)}</span>
                    <span class="home-spotlight-body">
                        <span class="home-spotlight-cat">${esc(p.catName || catName(p.cat))} · Vụ ${esc(sLabel)}</span>
                        <h3>${esc(p.name)}</h3>
                        <p class="home-spotlight-desc">${esc(p.desc || 'Trái cây tươi theo quy cách chuẩn tại FreshFruit.')}</p>
                        <span class="home-spotlight-foot">
                            <span class="home-spotlight-price">${onSale(p.variants[0]) ? saleMarkup(p.variants[0]) : money(p.price)} / ${esc(p.unit)}</span>
                            <span class="home-spotlight-link">Xem chi tiết</span>
                        </span>
                    </span>
                </a>`).join('');
            spotlightSection.hidden = false;
        }
    }

    async function loadHomeGroup(initial = false) {
        const current = ++seq;
        if (initial && tiles) {
            tiles.innerHTML = '<div class="home-cat-skeleton" aria-hidden="true"></div><div class="home-cat-skeleton" aria-hidden="true"></div>';
        }
        if (grid) grid.innerHTML = homeSkeletonCards(4);
        syncFilterControls();

        try {
            const res = await fetch(buildHomeUrl());
            if (!res.ok) throw new Error(res.status);
            const home = await res.json();
            if (current !== seq) return;

            const featured = Array.isArray(home.san_pham) ? home.san_pham.map(mapStore) : [];
            featured.forEach(upsertProduct);

            promotionProducts = (home.khuyen_mai || []).map(mapStore);
            promotionProducts.forEach(upsertProduct);
            renderPromotions();
            renderUpcoming(home.khuyen_mai_sap_dien_ra || []);
            if (initial) {
                const categories = Array.isArray(home.danh_muc) ? home.danh_muc : [];
                CATEGORIES.length = 0;
                categories.forEach((c) => CATEGORIES.push({ id: String(c.id), name: c.ten }));

                if (catSection && !categories.length) {
                    catSection.hidden = true;
                } else if (tiles) {
                    if (catSection) catSection.hidden = false;
                    tiles.innerHTML = categories.map((c) => `
                        <a class="home-cat-card" href="/san-pham?cat=${encodeURIComponent(c.id)}">
                            <span class="home-cat-top">
                                <span class="home-cat-thumb">${thumbMarkup(c.anh, c.ten, c.ten, '', true, 136, 136)}</span>
                                <span class="home-cat-count">${num(c.so_san_pham)} sản phẩm</span>
                            </span>
                            <span class="home-cat-info">
                                <strong>${esc(c.ten)}</strong>
                                <span class="home-cat-desc">${esc(categorySummaryDesc(c.ten))}</span>
                            </span>
                            <span class="home-cat-action">Xem nhóm hàng</span>
                        </a>`).join('');
                }
                renderFilterTabs(categories);
                renderSeasonSpotlight(featured);
                syncFilterControls();
            }

            if (grid) {
                if (featured.length) {
                    grid.innerHTML = featured.map((p) => productCard(p)).join('');
                } else if (state.key !== 'all') {
                    grid.innerHTML = '<div class="empty-state home-status"><p>Chưa có sản phẩm phù hợp trong nhóm này.</p><button class="btn btn-outline btn-sm mt-8" type="button" data-reset-home-filter>Xem sản phẩm nổi bật</button></div>';
                } else {
                    grid.innerHTML = '<div class="empty-state home-status"><p>Hiện chưa có sản phẩm nào đang mở bán.</p></div>';
                }
                bindProductGrid(grid);
            }
        } catch {
            if (current !== seq) return;
            if (initial) {
                if (catSection) catSection.hidden = false;
                if (tiles) tiles.innerHTML = '<p class="muted small home-status">Không tải được danh mục sản phẩm.</p>';
                if (spotlightSection) spotlightSection.hidden = true;
            }
            if (grid) {
                grid.innerHTML = '<div class="empty-state home-status"><p>Không tải được danh sách sản phẩm.</p><button class="btn btn-outline btn-sm mt-8" type="button" data-retry-products>Thử lại</button></div>';
            }
        }
    }

    if (filterHost && !filterHost.dataset.bound) {
        filterHost.dataset.bound = '1';
        filterHost.addEventListener('click', (e) => {
            const tab = e.target.closest('[data-filter-key]');
            if (!tab) return;
            state.key = tab.dataset.filterKey || 'all';
            state.catId = tab.dataset.filterCat || '';
            state.season = tab.dataset.filterSeason || '';
            syncFilterControls();
            loadHomeGroup(false);
        });
    }

    if (seasonPicker && !seasonPicker.dataset.bound) {
        seasonPicker.dataset.bound = '1';
        seasonPicker.addEventListener('click', (e) => {
            const tile = e.target.closest('[data-season-pick]');
            if (!tile) return;
            const picked = tile.dataset.seasonPick || '';
            if (state.season === picked && !state.catId) {
                state.key = 'all';
                state.season = '';
            } else {
                state.key = picked === activeSeason ? 'season' : `season-${picked}`;
                state.catId = '';
                state.season = picked;
            }
            syncFilterControls();
            loadHomeGroup(false);
            if (featuredSection && typeof featuredSection.scrollIntoView === 'function') {
                featuredSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
            }
        });
    }

    if (grid && !grid.dataset.homeRetryBound) {
        grid.dataset.homeRetryBound = '1';
        grid.addEventListener('click', async (e) => {
            if (e.target.closest('[data-retry-products]')) {
                await loadHomeGroup(state.key === 'all' && !CATEGORIES.length);
            } else if (e.target.closest('[data-reset-home-filter]')) {
                state.key = 'all';
                state.catId = '';
                state.season = '';
                syncFilterControls();
                await loadHomeGroup(false);
            }
        });
    }

    function setupHomeReveal() {
        if (typeof IntersectionObserver === 'undefined' || typeof document.querySelectorAll !== 'function') return;
        const nodes = [...document.querySelectorAll('[data-home-reveal]')];
        if (!nodes.length) return;
        const io = new IntersectionObserver((entries) => {
            entries.forEach((entry) => {
                if (!entry.isIntersecting) return;
                entry.target.classList.remove('home-reveal-pending');
                entry.target.classList.add('home-reveal-visible');
                io.unobserve(entry.target);
            });
        }, { threshold: 0.01, rootMargin: '0px 0px 40px 0px' });
        nodes.forEach((el) => {
            el.classList.add('home-reveal-pending');
            io.observe(el);
        });
    }

    setupHomeReveal();
    await loadHomeGroup(true);
}

/* =====================================================================
   DANH SÁCH SẢN PHẨM (Customer)
   ===================================================================== */
async function initShop() {
    const grid = $('#shopGrid');
    if (!grid) return;
    grid.innerHTML = '<p class="muted small home-status">Đang tải sản phẩm...</p>';
    if (!await loadProducts()) {
        grid.innerHTML = '<div class="empty-state home-status"><p>Không tải được danh sách sản phẩm.</p><button class="btn btn-outline btn-sm mt-8" type="button" data-retry-shop>Thử lại</button></div>';
        $('[data-retry-shop]', grid)?.addEventListener('click', initShop);
        return;
    }

    const params = new URLSearchParams(location.search);
    const state = { q: params.get('q') || '', cat: params.get('cat') || '', season: params.get('mua') || '', sort: 'default', page: 1 };
    const pageSize = 8;

    const search = $('#shopSearch');
    const category = $('#shopCategory');
    const season = $('#shopSeason');
    const sort = $('#shopSort');
    category.innerHTML = '<option value="">Tất cả danh mục</option>';
    CATEGORIES.forEach((c) => category.add(new Option(c.name, c.id)));
    search.value = state.q;
    category.value = state.cat;
    if (season) season.value = state.season;

    function filtered() {
        let list = [...PRODUCTS];
        if (state.q) list = list.filter((p) => khopTuKhoa(p.name, state.q) || khopTuKhoa(p.catName, state.q));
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
        grid.innerHTML = slice.map((p) => productCard(p)).join('');
        $('#shopEmpty').hidden = list.length > 0;
        $('#shopCount').textContent = `${list.length} sản phẩm`;
        renderPagination($('#shopPagination'), state.page, pages, (p) => { state.page = p; render(); window.scrollTo({ top: 0, behavior: 'smooth' }); });
        bindProductGrid(grid);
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
// shortcut: dữ liệu mẫu dùng chung một plant_type_id, chuyển sang mã loại quả khi danh mục có mã riêng.
const compoundFruits = new Set([
    'dau tam', 'dau da', 'dua hau', 'dua luoi', 'dua le', 'dua gang', 'dua chuot',
    'chanh day', 'chanh leo', 'hong xiem', 'tao tau', 'tao meo', 'thanh long',
    'sau rieng', 'mang cut', 'vu sua', 'chom chom', 'so ri', 'bon bon', 'xuan dao',
    'ma cau', 'viet quat', 'phuc bon'
]);

function fruitGroup(name) {
    const words = String(name ?? '').normalize('NFC').toLowerCase()
        .replace(/^(quả|trái)\s+/, '').match(/[\p{L}\d]+/gu) || [];
    if (!words.length) return '';
    const pair = boDau(words.slice(0, 2).join(' '));
    if (compoundFruits.has(pair)) return pair;
    // Bỏ dấu cả ba tên này sẽ cho cùng một khóa "dua".
    if (['dừa', 'dứa', 'dưa'].includes(words[0])) return words[0];
    return boDau(words[0]);
}

function relatedProducts(product, catalog) {
    const group = fruitGroup(product.name);
    if (!group) return [];
    return catalog.filter((candidate) => candidate.id !== product.id && fruitGroup(candidate.name) === group);
}

async function initProductDetail() {
    const root = $('#detailRoot');
    if (!root) return;
    const id = Number(document.body.dataset.productId || location.pathname.split('/').pop());
    let p = Number.isFinite(id) ? await refreshSingleProduct(id) : null;
    root.setAttribute('aria-busy', 'false');
    if (!p) {
        root.innerHTML = '<div class="card empty-state"><p>Sản phẩm không còn bán hoặc không tồn tại.</p><div class="mt-16"><a href="/san-pham" class="btn btn-outline">Quay lại danh sách</a></div></div>';
        return;
    }

    $('.detail-gallery', root).innerHTML = thumbMarkup(p.image, p.name, p.name, '', false);
    $('#detailCategory').textContent = p.catName || catName(p.cat);
    $('#detailName').textContent = p.name;
    $('#detailMeta').textContent = `Mã SP${String(p.id).padStart(3, '0')}`;
    $('#detailDesc').textContent = p.desc.trim() || 'Sản phẩm chưa có mô tả.';
    if ($('#detailSeasons')) $('#detailSeasons').textContent = 'Mùa vụ: ' + p.seasons.map(s => SEASON_LABEL[s] || s).join(', ');

    const requested = new URLSearchParams(location.search).get('sku');
    const selected = p.variants.find(v => String(v.sku_id) === requested) ?? p.variants.find(v => v.sku_id === p.sku);
    let selectedSku = selected?.sku_id ?? null;
    const variantWrap = $('#detailVariants');
    const detailStock = $('#detailStock');
    const qtyButtons = $$('[data-qty]', root);
    const qty = $('#detailQty');
    const addBtn = $('#detailAdd');

    function syncDetail() {
        const chosen = selectedSku == null ? null : selectedVariantOf(p, selectedSku);
        const multi = p.variants.length > 1;
        const price = $('#detailPrice');
        if (onSale(chosen)) price.innerHTML = `${saleMarkup(chosen)} /${esc(chosen.unit)}`;
        else price.textContent = `${multi && !chosen ? 'Từ ' : ''}${money(chosen ? chosen.price : p.price)} /${chosen ? chosen.unit : p.unit}`;
        const out = chosen && chosen.stock !== null && chosen.stock <= 0;
        detailStock.textContent = !chosen || chosen.stock === null ? 'Chưa tải được số lượng còn bán.'
            : out ? 'Hết hàng' : `Hàng tồn kho: ${num(chosen.stock)}`;
        variantWrap.hidden = !multi;
        if (multi) {
            variantWrap.innerHTML = `<div class="variant-pills" role="radiogroup" aria-label="Chọn quy cách">${p.variants.map((v) => {
                const active = chosen && chosen.sku_id === v.sku_id;
                const soldOut = v.stock !== null && v.stock <= 0;
                return `<button type="button" class="variant-pill${active ? ' active' : ''}${soldOut ? ' is-out' : ''}" data-detail-sku="${v.sku_id}" role="radio" aria-checked="${active ? 'true' : 'false'}">${esc(v.unit)}</button>`;
            }).join('')}</div>`;
        }
        addBtn.disabled = qty.disabled = !chosen || chosen.stock === null || out;
        qtyButtons.forEach((button) => { button.disabled = qty.disabled; });
        addBtn.textContent = !chosen ? 'Chọn quy cách' : 'Thêm vào giỏ';
        if (chosen && chosen.stock !== null && chosen.stock > 0) {
            qty.max = String(chosen.stock);
            if (Number(qty.value) > chosen.stock) qty.value = String(chosen.stock);
        } else {
            qty.max = '50';
        }
    }

    variantWrap.addEventListener('click', (e) => {
        const pill = e.target.closest('[data-detail-sku]');
        if (!pill) return;
        selectedSku = Number(pill.dataset.detailSku);
        syncDetail();
    });

    qtyButtons.forEach((b) =>
        b.addEventListener('click', () => {
            const max = Number(qty.max) || 50;
            const v = Number(qty.value) + Number(b.dataset.qty);
            qty.value = Math.min(max, Math.max(1, v));
        })
    );
    addBtn.addEventListener('click', async () => {
        const chosen = selectedSku == null ? null : selectedVariantOf(p, selectedSku);
        if (!chosen || chosen.stock === null || chosen.stock <= 0) return;
        addBtn.disabled = true;
        addBtn.textContent = 'Đang thêm...';
        try {
            await addToCartSku(chosen.sku_id, p.name, Math.min(chosen.stock, Math.max(1, Math.floor(Number(qty.value) || 1))));
        } catch (err) {
            const updated = await refreshSingleProduct(p.id);
            if (updated) p = updated;
            toast(err.message || 'Không thêm được vào giỏ.', 'error');
        } finally {
            syncDetail();
        }
    });

    syncDetail();

    const relatedGrid = $('#relatedGrid');
    if (relatedGrid) {
        const list = await loadProducts();
        const poolAll = list || PRODUCTS;
        const pool = relatedProducts(p, poolAll).slice(0, 4);
        const relatedSection = $('#relatedProducts');
        if (relatedSection) relatedSection.hidden = !pool.length;
        relatedGrid.innerHTML = pool.map((item) => productCard(item)).join('');
        bindProductGrid(relatedGrid);
    }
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
        if (state.q) list = list.filter((o) => khopTuKhoa(`${o.code} ${o.customer}`, state.q));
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
            list = list.filter((c) => khopTuKhoa(`${c.name} ${c.email} ${c.phone}`, state.q));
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
        if (state.q) list = list.filter((v) => khopTuKhoa(v.code, state.q));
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
   KHỞI CHẠY THEO TRANG
   ===================================================================== */
document.addEventListener('DOMContentLoaded', async () => {
    updateCartBadge();
    initHeaderSearch();
    window.addEventListener('cart:changed', updateCartBadge);
    const page = document.body.dataset.page;
    if (page === 'product-detail') return initProductDetail();
    const routes = {
        home: initHome,
        shop: initShop,
        'product-detail': initProductDetail,
        // Luồng chung: trang tải xong -> đọc <body data-page> -> gọi đúng hàm init -> render, gắn sự kiện.
        'admin-dashboard': initAdminDashboard,
        'admin-orders': initAdminOrders,
        'admin-customers': initAdminCustomers,
        'admin-promotions': initAdminPromotions
    };
    if (routes[page]) await routes[page]();
});
