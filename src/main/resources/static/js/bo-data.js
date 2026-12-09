'use strict';

/* =====================================================================
   FreshFruit - bo-data.js
   Dữ liệu mock + quy tắc nghiệp vụ của back-office vận hành kho.
   Mọi hàm ghi (bo.xxx) kiểm tra như server sẽ làm và ném BoError(message, field).
   Dữ liệu lưu trong localStorage để các luồng nối nhau (phiếu mua -> lô -> đóng gói -> tồn).
   Không gọi API thật.
   ===================================================================== */

const BO_LOW_STOCK = 15;   // shortcut: ngưỡng SKU tồn thấp đặt cứng, nối với app_settings khi có backend
const BO_NEAR_EXPIRY = 3;  // shortcut: lô sắp hết hạn = còn <= 3 ngày, nối với app_settings khi có backend
const BO_SAMPLE_IMAGES = ['cam.jpg', 'xoai.jpg', 'nho.jpg', 'chanh.jpg', 'dao.jpg', 'kiwi.jpg', 'tao.jpg', 'le.jpg'];

const BO_DOC_TYPES = {
    packing: ['Đóng gói', 'DG'], purchase_in: ['Nhập hàng', 'NK'], reserve: ['Giữ hàng', 'GG'], release: ['Nhả hàng', 'NH'],
    issue: ['Xuất kho', 'PX'], disposal: ['Hủy hàng', 'PH'], waste: ['Hao hụt', 'HH'], adjust: ['Điều chỉnh tồn', 'DC'],
    lock: ['Khóa lô', 'KL'], return_in: ['Hoàn kho', 'HK']
};

const boNorm = (s) => String(s).trim().toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/đ/g, 'd');

/* ---------------- Dữ liệu mẫu ---------------- */
function boSeed() {
    const T = boYmd, at = (off, h = 9) => { const d = new Date(); d.setDate(d.getDate() + off); d.setHours(h, 0, 0, 0); return d.toISOString(); };
    const db = {
        counters: { MN: 4, TH: 3, PM: 4 },
        categories: [
            { id: 1, name: 'Cam quýt', desc: 'Cam, quýt các loại', visible: true },
            { id: 2, name: 'Xoài và trái cây nhiệt đới', desc: 'Xoài, mít, thanh long', visible: true },
            { id: 3, name: 'Bưởi', desc: 'Bưởi da xanh, bưởi năm roi', visible: true },
            { id: 4, name: 'Nho và quả mọng', desc: 'Nho, dâu, việt quất', visible: true },
            { id: 5, name: 'Trái cây sấy', desc: 'Chưa có sản phẩm', visible: false }
        ],
        plantTypes: [{ id: 1, name: 'Cam quýt' }, { id: 2, name: 'Xoài' }, { id: 3, name: 'Bưởi' }, { id: 4, name: 'Nho' }],
        seasons: [{ id: 'xuan', name: 'Xuân' }, { id: 'ha', name: 'Hạ' }, { id: 'thu', name: 'Thu' }, { id: 'dong', name: 'Đông' }],
        units: [{ code: 'kg', name: 'Ki-lô-gam', factor: 1 }, { code: 'g', name: 'Gam', factor: 0.001 }],
        products: [
            { id: 1, name: 'Cam sành', catId: 1, plantId: 1, desc: 'Cam sành mọng nước, vị chua ngọt.', seasons: ['thu', 'dong'], status: 'on', skuPrefix: 'CAM', images: [{ id: 1, file: 'cam.jpg', label: 'cam-sanh-1.jpg', primary: true }, { id: 2, file: 'chanh.jpg', label: 'cam-sanh-2.jpg', primary: false }] },
            { id: 2, name: 'Xoài cát Hòa Lộc', catId: 2, plantId: 2, desc: 'Xoài cát ngọt, thơm, ít xơ.', seasons: ['xuan', 'ha'], status: 'on', skuPrefix: 'XOAI', images: [{ id: 3, file: 'xoai.jpg', label: 'xoai-cat.jpg', primary: true }] },
            { id: 3, name: 'Bưởi da xanh', catId: 3, plantId: 3, desc: 'Bưởi da xanh ruột hồng, ngọt thanh.', seasons: ['thu', 'dong'], status: 'on', skuPrefix: 'BUOI', images: [] },
            { id: 4, name: 'Nho xanh không hạt', catId: 4, plantId: 4, desc: 'Nho xanh giòn, không hạt.', seasons: ['ha'], status: 'off', skuPrefix: 'NHO', images: [{ id: 4, file: 'nho.jpg', label: 'nho-xanh.jpg', primary: true }] },
            { id: 5, name: 'Bưởi Năm Roi', catId: 3, plantId: null, desc: 'Bưởi Năm Roi Bình Minh.', seasons: [], status: 'off', skuPrefix: 'BUOIN', images: [] },
            { id: 6, name: 'Quýt đường', catId: 1, plantId: 1, desc: 'Quýt đường vỏ mỏng, rất ngọt.', seasons: ['dong'], status: 'off', skuPrefix: 'QUYT', images: [] }
        ],
        variants: [
            { id: 1, productId: 1, qty: 500, unit: 'g', sku: 'CAM-500G', active: true, price: 22000 },
            { id: 2, productId: 1, qty: 1, unit: 'kg', sku: 'CAM-1KG', active: true, price: 45000 },
            { id: 3, productId: 1, qty: 2, unit: 'kg', sku: 'CAM-2KG', active: false, price: 85000 },
            { id: 4, productId: 2, qty: 1, unit: 'kg', sku: 'XOAI-1KG', active: true, price: 65000 },
            { id: 5, productId: 2, qty: 2, unit: 'kg', sku: 'XOAI-2KG', active: true, price: 125000 },
            { id: 6, productId: 3, qty: 1, unit: 'kg', sku: 'BUOI-1KG', active: true, price: 52000 },
            { id: 7, productId: 5, qty: 1, unit: 'kg', sku: 'BUOIN-1KG', active: true, price: null },
            { id: 8, productId: 6, qty: 1, unit: 'kg', sku: 'QUYT-1KG', active: true, price: 70000 }
        ],
        priceHistory: [
            { id: 1, variantId: 2, sku: 'CAM-1KG', oldPrice: 42000, newPrice: 45000, at: at(-10), by: 'Trần Thị Mai (Shop Owner)' },
            { id: 2, variantId: 4, sku: 'XOAI-1KG', oldPrice: 60000, newPrice: 65000, at: at(-8), by: 'Trần Thị Mai (Shop Owner)' },
            { id: 3, variantId: 1, sku: 'CAM-500G', oldPrice: 20000, newPrice: 22000, at: at(-6), by: 'Trần Thị Mai (Shop Owner)' },
            { id: 4, variantId: 2, sku: 'CAM-1KG', oldPrice: null, newPrice: 42000, at: at(-30), by: 'Trần Thị Mai (Shop Owner)' }
        ],
        suppliers: [
            { id: 1, name: 'Vườn cam Cao Phong', phone: '0912345678', address: 'Cao Phong, Hòa Bình', active: true },
            { id: 2, name: 'HTX xoài Hòa Lộc', phone: '0987654321', address: 'Cái Bè, Tiền Giang', active: true },
            { id: 3, name: 'Nho Ninh Thuận Fresh', phone: '0933222111', address: 'Ninh Phước, Ninh Thuận', active: true },
            { id: 4, name: 'Trang trại bưởi Đoan Hùng', phone: '0905111222', address: 'Đoan Hùng, Phú Thọ', active: false }
        ],
        purchases: [
            { id: 1, code: 'PM-0001', supplierId: 1, date: T(-3), by: 'Lê Văn Hùng (Staff kho)', lines: [{ id: 1, productId: 1, weightKg: 100, unitPrice: 28000, harvestDate: T(-3), expiry: T(11), supplierLot: 'CP-2211', lotId: 1, qc: true, passKg: 95, failKg: 5, reason: 'Dập nát do vận chuyển' }] },
            { id: 2, code: 'PM-0002', supplierId: 2, date: T(-5), by: 'Lê Văn Hùng (Staff kho)', lines: [{ id: 2, productId: 2, weightKg: 80, unitPrice: 45000, harvestDate: T(-5), expiry: T(2), supplierLot: '', lotId: 2, qc: true, passKg: 76, failKg: 4, reason: 'Chín nhũn' }] },
            { id: 3, code: 'PM-0003', supplierId: 3, date: T(-1), by: 'Lê Văn Hùng (Staff kho)', lines: [{ id: 3, productId: 4, weightKg: 50, unitPrice: 90000, harvestDate: T(-1), expiry: T(9), supplierLot: 'NNT-0912', lotId: 3, qc: false, passKg: null, failKg: null, reason: '' }] },
            { id: 4, code: 'PM-0004', supplierId: 4, date: T(-20), by: 'Lê Văn Hùng (Staff kho)', lines: [{ id: 4, productId: 3, weightKg: 50, unitPrice: 15000, harvestDate: T(-20), expiry: T(-5), supplierLot: 'DH-77', lotId: 4, qc: true, passKg: 48, failKg: 2, reason: 'Sâu bệnh' }] }
        ],
        lots: [
            { id: 1, code: 'MN-0001', source: 'external', productId: 1, supplierId: 1, purchaseLineId: 1, harvestDate: T(-3), expiry: T(11), receivedKg: 100, passKg: 95, packedKg: 40, wasteKg: 0, disposedKg: 0, costPerKg: 28000, locked: false },
            { id: 2, code: 'MN-0002', source: 'external', productId: 2, supplierId: 2, purchaseLineId: 2, harvestDate: T(-5), expiry: T(2), receivedKg: 80, passKg: 76, packedKg: 36, wasteKg: 0, disposedKg: 0, costPerKg: 45000, locked: false },
            { id: 3, code: 'MN-0003', source: 'external', productId: 4, supplierId: 3, purchaseLineId: 3, harvestDate: T(-1), expiry: T(9), receivedKg: 50, passKg: null, packedKg: 0, wasteKg: 0, disposedKg: 0, costPerKg: 90000, locked: false },
            { id: 4, code: 'MN-0004', source: 'external', productId: 3, supplierId: 4, purchaseLineId: 4, harvestDate: T(-20), expiry: T(-5), receivedKg: 50, passKg: 48, packedKg: 20, wasteKg: 0, disposedKg: 0, costPerKg: 15000, locked: true, lockedAt: at(-4, 0), lockReason: 'Quá hạn dùng' },
            { id: 5, code: 'TH-0001', source: 'harvest', productId: 3, supplierId: null, harvestDate: T(-4), expiry: T(26), receivedKg: 200, passKg: 200, packedKg: 60, wasteKg: 0, disposedKg: 0, costPerKg: 18000, locked: false },
            { id: 6, code: 'TH-0002', source: 'harvest', productId: 1, supplierId: null, harvestDate: T(-2), expiry: T(12), receivedKg: 120, passKg: 120, packedKg: 30, wasteKg: 0, disposedKg: 0, costPerKg: null, locked: false },
            { id: 7, code: 'TH-0003', source: 'harvest', productId: 2, supplierId: null, harvestDate: T(-9), expiry: T(-1), receivedKg: 60, passKg: 60, packedKg: 24, wasteKg: 0, disposedKg: 0, costPerKg: 40000, locked: false }
        ],
        stock: [
            { variantId: 1, lotId: 1, onHand: 30 }, { variantId: 2, lotId: 1, onHand: 25 },
            { variantId: 4, lotId: 2, onHand: 20 }, { variantId: 5, lotId: 2, onHand: 8 },
            { variantId: 6, lotId: 4, onHand: 20 }, { variantId: 6, lotId: 5, onHand: 60 },
            { variantId: 1, lotId: 6, onHand: 20 }, { variantId: 2, lotId: 6, onHand: 20 },
            { variantId: 4, lotId: 7, onHand: 12 }, { variantId: 5, lotId: 7, onHand: 6 }
        ],
        orders: [
            { code: 'DH-1042', customer: 'Nguyễn Thị Lan', deliveryDate: T(1), status: 'confirmed', lines: [{ id: 1, variantId: 2, lotId: 1, qty: 3, scanned: false }, { id: 2, variantId: 4, lotId: 2, qty: 2, scanned: false }] },
            { code: 'DH-1043', customer: 'Phạm Quốc Bảo', deliveryDate: T(1), status: 'confirmed', lines: [{ id: 1, variantId: 6, lotId: 5, qty: 4, scanned: false }, { id: 2, variantId: 1, lotId: 1, qty: 2, scanned: false }] },
            { code: 'DH-1044', customer: 'Đỗ Minh Châu', deliveryDate: T(2), status: 'confirmed', lines: [{ id: 1, variantId: 5, lotId: 2, qty: 2, scanned: false }] },
            { code: 'DH-1041', customer: 'Võ Thị Hà', deliveryDate: T(1), status: 'cancelled', lines: [{ id: 1, variantId: 2, lotId: 1, qty: 5, scanned: false }] },
            { code: 'DH-1040', customer: 'Lý Văn Sơn', deliveryDate: T(0), status: 'shipped_out', lines: [{ id: 1, variantId: 2, lotId: 1, qty: 4, scanned: true }, { id: 2, variantId: 6, lotId: 5, qty: 3, scanned: true }] }
        ],
        docs: []
    };

    // Chứng từ mẫu: sinh theo thứ tự thời gian rồi đánh mã.
    const raw = [];
    const lotOf = (id) => db.lots.find((l) => l.id === id), varOf = (id) => db.variants.find((v) => v.id === id);
    const prodOf = (id) => db.products.find((p) => p.id === id);
    const w = (v) => v.qty * (v.unit === 'kg' ? 1 : 0.001);
    const push = (type, when, by, lines, note = '', extra = {}) => raw.push({ type, at: when, by, note, lines, ...extra });
    db.lots.filter((l) => l.source === 'external').forEach((l) => {
        const p = db.purchases.find((x) => x.lines.some((ln) => ln.lotId === l.id));
        push('purchase_in', at(Math.round((new Date(l.harvestDate) - new Date(T(0))) / 86400000), 10), p.by, [{ item: prodOf(l.productId).name, lotCode: l.code, kg: l.receivedKg }], `Phiếu mua ${p.code}`);
    });
    db.stock.forEach((s) => {
        const l = lotOf(s.lotId), v = varOf(s.variantId);
        push('packing', at(Math.min(0, Math.round((new Date(l.harvestDate) - new Date(T(0))) / 86400000) + 1), 14), 'Lê Văn Hùng (Staff kho)', [{ item: v.sku, lotCode: l.code, qty: s.onHand, kg: s.onHand * w(v) }]);
    });
    db.orders.filter((o) => o.status === 'confirmed').forEach((o) => o.lines.forEach((ln) =>
        push('reserve', at(0, 8), 'Hệ thống', [{ item: varOf(ln.variantId).sku, lotCode: lotOf(ln.lotId).code, qty: ln.qty }], `Giữ hàng đơn ${o.code}`)));
    push('lock', at(-4, 0), 'Hệ thống', [{ item: 'Lô MN-0004', lotCode: 'MN-0004', kg: 28 }], 'Quá hạn dùng');
    const issueLine = (variantId, lotId, qty, price) => {
        const v = varOf(variantId), l = lotOf(lotId);
        return { variantId, item: v.sku, productId: v.productId, lotCode: l.code, qty, weightKg: w(v), kg: qty * w(v), price, costPerKg: l.costPerKg ?? 0, returned: 0 };
    };
    push('issue', at(0, 9), 'Lê Văn Hùng (Staff kho)', [issueLine(2, 1, 4, 45000), issueLine(6, 5, 3, 52000)], 'Xuất cho đơn DH-1040', { orderCode: 'DH-1040' });
    const cycle = [[2, 1], [4, 2], [6, 5], [1, 1], [5, 2], [2, 6], [4, 2], [6, 5], [2, 1], [5, 2], [1, 6], [4, 2]];
    cycle.forEach(([vid, lid], i) => {
        const v = varOf(vid), day = i + 1;
        const [v2, l2] = cycle[(i + 3) % cycle.length];
        push('issue', at(-day, 15), 'Lê Văn Hùng (Staff kho)',
            [issueLine(vid, lid, (i % 4) + 2, (v.price ?? 0) - (i % 3) * 1000), issueLine(v2, l2, (i % 3) + 1, varOf(v2).price - 500)],
            `Xuất cho đơn DH-09${boPad(day)}`, { orderCode: `DH-09${boPad(day)}` });
    });
    raw.sort((a, b) => new Date(a.at) - new Date(b.at));
    raw.forEach((d, i) => {
        const prefix = BO_DOC_TYPES[d.type][1];
        db.counters[prefix] = (db.counters[prefix] || 0) + 1;
        db.docs.push({ id: i + 1, code: `${prefix}-${String(db.counters[prefix]).padStart(4, '0')}`, ...d });
    });
    db.docs.reverse();
    return db;
}

let boDb = (() => { try { return JSON.parse(localStorage.getItem(BO_KEY)) || boSeed(); } catch { return boSeed(); } })();
const boSave = () => localStorage.setItem(BO_KEY, JSON.stringify(boDb));
boSave();

/* =====================================================================
   API MOCK (bo.*)
   ===================================================================== */
const bo = {
    get db() { return boDb; },
    save: boSave,
    today: () => boYmd(0),

    /* ---------- Tra cứu ---------- */
    category: (id) => boDb.categories.find((c) => c.id === Number(id)),
    product: (id) => boDb.products.find((p) => p.id === Number(id)),
    variant: (id) => boDb.variants.find((v) => v.id === Number(id)),
    lot: (id) => boDb.lots.find((l) => l.id === Number(id)),
    lotByCode: (code) => boDb.lots.find((l) => l.code === code),
    supplier: (id) => boDb.suppliers.find((s) => s.id === Number(id)),
    plant: (id) => boDb.plantTypes.find((p) => p.id === Number(id)),
    order: (code) => boDb.orders.find((o) => o.code === code),
    doc: (id) => boDb.docs.find((d) => d.id === Number(id)),
    variantsOf: (productId) => boDb.variants.filter((v) => v.productId === Number(productId)),
    weight: (v) => v.qty * (v.unit === 'kg' ? 1 : 0.001),
    variantLabel: (v) => `${v.sku} - ${bo.product(v.productId).name} ${v.qty} ${v.unit}`,
    mainImage: (p) => (p.images.find((i) => i.primary) || p.images[0])?.file,

    /* ---------- Lô ---------- */
    rawLeft: (l) => Math.max(0, (l.passKg || 0) - l.packedKg - l.wasteKg - l.disposedKg),
    daysLeft: (l) => Math.round((new Date(l.expiry) - new Date(bo.today())) / 86400000),
    lotOnHand: (l) => boDb.stock.filter((s) => s.lotId === l.id).reduce((n, s) => n + s.onHand, 0),
    lotHasStock: (l) => bo.rawLeft(l) > 0 || bo.lotOnHand(l) > 0,
    lotState: (l) => l.locked ? ['Đã khóa', 'danger'] : l.passKg === null ? ['Chờ kiểm', 'warning'] : l.passKg === 0 ? ['Không đạt', 'danger'] : bo.daysLeft(l) < 0 ? ['Quá hạn', 'danger'] : ['Đạt', 'success'],
    lotPackable: (l) => !l.locked && l.passKg > 0 && bo.daysLeft(l) >= 0 && bo.rawLeft(l) > 0,
    lotNearExpiry: (l) => !l.locked && bo.daysLeft(l) >= 0 && bo.daysLeft(l) <= BO_NEAR_EXPIRY && bo.lotHasStock(l),
    lotNeedsDisposal: (l) => (l.locked || bo.daysLeft(l) < 0) && bo.lotHasStock(l),
    lotLockHistory: (l) => boDb.docs.filter((d) => d.type === 'lock' && d.lines.some((x) => x.lotCode === l.code)),

    /* ---------- Tồn ---------- */
    reserved: (variantId, lotId) => boDb.orders.filter((o) => o.status === 'confirmed')
        .reduce((n, o) => n + o.lines.filter((l) => l.variantId === variantId && l.lotId === lotId).reduce((m, l) => m + l.qty, 0), 0),
    stockRows: () => boDb.stock.map((s) => {
        const reserved = bo.reserved(s.variantId, s.lotId), lot = bo.lot(s.lotId);
        return { ...s, variant: bo.variant(s.variantId), lot, reserved, available: lot.locked ? 0 : Math.max(0, s.onHand - reserved) };
    }),
    skuAvailable: (variantId) => bo.stockRows().filter((r) => r.variantId === variantId).reduce((n, r) => n + r.available, 0),
    lowSkus: () => boDb.variants.filter((v) => v.active && bo.skuAvailable(v.id) < BO_LOW_STOCK && boDb.stock.some((s) => s.variantId === v.id)),
    stockRow(variantId, lotId, create = false) {
        let s = boDb.stock.find((x) => x.variantId === variantId && x.lotId === lotId);
        if (!s && create) { s = { variantId, lotId, onHand: 0 }; boDb.stock.push(s); }
        return s;
    },
    addDoc(type, lines, note = '', extra = {}) {
        const prefix = BO_DOC_TYPES[type][1];
        boDb.counters[prefix] = (boDb.counters[prefix] || 0) + 1;
        const d = { id: Math.max(0, ...boDb.docs.map((x) => x.id)) + 1, code: `${prefix}-${String(boDb.counters[prefix]).padStart(4, '0')}`, type, at: new Date().toISOString(), by: boUser(), note, lines, ...extra };
        boDb.docs.unshift(d);
        return d;
    },

    /* ---------- Luồng 1: danh mục ---------- */
    catCount: (id) => boDb.products.filter((p) => p.catId === id).length,
    catSave(id, { name, desc }) {
        name = (name || '').trim();
        boEnsure(name, 'Nhập tên danh mục.', 'name');
        boEnsure(!boDb.categories.some((c) => c.id !== id && boNorm(c.name) === boNorm(name)), 'Tên danh mục đã tồn tại trong shop.', 'name');
        if (id) Object.assign(bo.category(id), { name, desc: (desc || '').trim() });
        else boDb.categories.push({ id: Math.max(0, ...boDb.categories.map((c) => c.id)) + 1, name, desc: (desc || '').trim(), visible: true });
        boSave();
    },
    catToggle(id) { const c = bo.category(id); c.visible = !c.visible; boSave(); return c.visible; },
    catMove(id, targetId) {
        const list = boDb.categories, from = list.findIndex((c) => c.id === id), to = list.findIndex((c) => c.id === targetId);
        if (from < 0 || to < 0 || from === to) return;
        list.splice(to, 0, list.splice(from, 1)[0]);
        boSave();
    },

    /* ---------- Luồng 2, 3: sản phẩm ---------- */
    skuPrefix(name, selfId) {
        const words = boNorm(name).replace(/[^a-z0-9 ]/g, '').split(/\s+/).filter(Boolean).map((x) => x.toUpperCase());
        const used = (p) => boDb.products.some((x) => x.id !== selfId && x.skuPrefix === p);
        const tries = [words[0], words[0] + words.slice(1).map((x) => x[0]).join('')];
        return tries.find((p) => p && !used(p)) || words[0] + (boDb.products.length + 1);
    },
    productSave(id, { name, catId, plantId, desc, seasons }) {
        name = (name || '').trim();
        boEnsure(name, 'Nhập tên sản phẩm.', 'name');
        boEnsure(catId, 'Chọn danh mục.', 'catId');
        boEnsure(plantId, 'Chọn loại cây (bắt buộc, dùng để tính hạn dùng của lô).', 'plantId');
        boEnsure(!boDb.products.some((p) => p.id !== id && p.catId === Number(catId) && boNorm(p.name) === boNorm(name)), 'Danh mục này đã có sản phẩm trùng tên.', 'name');
        const data = { name, catId: Number(catId), plantId: Number(plantId), desc: (desc || '').trim(), seasons };
        let p;
        if (id) { p = bo.product(id); Object.assign(p, data); }
        else { p = { id: Math.max(0, ...boDb.products.map((x) => x.id)) + 1, status: 'off', images: [], skuPrefix: bo.skuPrefix(name), ...data }; boDb.products.push(p); }
        boSave();
        return p;
    },
    // Bật bán: chặn khi thiếu biến thể đang bán hoặc loại cây. e.missing liệt kê cái thiếu.
    productSetStatus(id, on) {
        const p = bo.product(id);
        if (on) {
            const missing = [];
            if (!bo.variantsOf(id).some((v) => v.active)) missing.push('variant');
            if (!p.plantId) missing.push('plant');
            if (missing.length) throw new BoError('Chưa bật bán được: sản phẩm thiếu ' + missing.map((m) => m === 'variant' ? 'biến thể đang bán' : 'loại cây').join(' và ') + '.', null, { missing });
        }
        p.status = on ? 'on' : 'off';
        boSave();
    },
    imageAdd(productId, file) {
        boEnsure(file, 'Chọn một tệp ảnh.', 'file');
        boEnsure(/\.(jpe?g|png|webp)$/i.test(file.name), 'Chỉ nhận ảnh JPG, PNG hoặc WebP.', 'file');
        boEnsure(file.size <= 2 * 1024 * 1024, 'Ảnh lớn hơn 2 MB.', 'file');
        const p = bo.product(productId);
        const n = boDb.products.reduce((s, x) => s + x.images.length, 0);
        p.images.push({ id: Math.max(0, ...boDb.products.flatMap((x) => x.images.map((i) => i.id))) + 1, file: BO_SAMPLE_IMAGES[n % BO_SAMPLE_IMAGES.length], label: file.name, primary: !p.images.length });
        boSave();
    },
    imagePrimary(productId, imageId) { bo.product(productId).images.forEach((i) => { i.primary = i.id === imageId; }); boSave(); },
    imageRemove(productId, imageId) {
        const p = bo.product(productId), was = p.images.find((i) => i.id === imageId);
        p.images = p.images.filter((i) => i.id !== imageId);
        if (was?.primary && p.images[0]) p.images[0].primary = true;
        boSave();
    },

    /* ---------- Luồng 4: biến thể ---------- */
    variantHasOrder: (v) => boDb.orders.some((o) => o.lines.some((l) => l.variantId === v.id)),
    variantHasActivity: (v) => bo.variantHasOrder(v) || boDb.stock.some((s) => s.variantId === v.id) || boDb.docs.some((d) => d.lines.some((l) => l.variantId === v.id)),
    variantSave(id, { productId, qty, unit }) {
        qty = Number(qty);
        boEnsure(Number.isInteger(qty) && qty >= 1, 'Số lượng phải là số nguyên từ 1 trở lên.', 'qty');
        boEnsure(boDb.units.some((u) => u.code === unit), 'Chọn đơn vị cân (kg hoặc g).', 'unit');
        boEnsure(!boDb.variants.some((v) => v.id !== id && v.productId === productId && v.qty === qty && v.unit === unit), `Sản phẩm đã có biến thể ${qty} ${unit}.`, 'qty');
        if (id) {
            const v = bo.variant(id);
            boEnsure(!bo.variantHasActivity(v) || (v.qty === qty && v.unit === unit), 'Biến thể đã có phát sinh: không đổi được số lượng và đơn vị cân.', 'qty');
            Object.assign(v, { qty, unit });
        } else {
            const p = bo.product(productId);
            boDb.variants.push({ id: Math.max(0, ...boDb.variants.map((v) => v.id)) + 1, productId, qty, unit, sku: `${p.skuPrefix}-${qty}${unit.toUpperCase()}`, active: true, price: null });
        }
        boSave();
    },
    variantActive(id, active) { bo.variant(id).active = active; boSave(); },

    /* ---------- Luồng 5: giá ---------- */
    // Giá nhập cao nhất của các lô còn tồn (cùng sản phẩm) quy theo khối lượng biến thể.
    minPrice(v) {
        const costs = boDb.lots.filter((l) => l.productId === v.productId && l.costPerKg != null && bo.lotHasStock(l)).map((l) => l.costPerKg);
        return costs.length ? Math.ceil(Math.max(...costs) * bo.weight(v)) : null;
    },
    priceSet(variantId, price) {
        const v = bo.variant(variantId);
        boEnsure(v, 'Chọn biến thể.', 'variantId');
        price = Number(price);
        boEnsure(Number.isInteger(price) && price > 0, 'Giá phải là số nguyên dương (đồng).', 'price');
        boEnsure(price !== v.price, 'Giá mới trùng giá hiện hành.', 'price');
        const min = bo.minPrice(v);
        boEnsure(min === null || price >= min, `Giá bán thấp hơn giá nhập. Giá thấp nhất được phép: ${money(min)}.`, 'price');
        boDb.priceHistory.unshift({ id: Math.max(0, ...boDb.priceHistory.map((h) => h.id)) + 1, variantId, sku: v.sku, oldPrice: v.price, newPrice: price, at: new Date().toISOString(), by: boUser() });
        v.price = price;
        boSave();
    },

    /* ---------- Luồng 6: nhà cung cấp ---------- */
    supplierSave(id, { name, phone, address }) {
        name = (name || '').trim(); phone = (phone || '').replace(/\s/g, '');
        boEnsure(name, 'Nhập tên nhà cung cấp.', 'name');
        boEnsure(/^0\d{9}$/.test(phone), 'Số điện thoại gồm 10 số, bắt đầu bằng 0.', 'phone');
        boEnsure(!boDb.suppliers.some((s) => s.id !== id && s.phone === phone), 'Số điện thoại đã thuộc nhà cung cấp khác.', 'phone');
        boEnsure((address || '').trim(), 'Nhập địa chỉ.', 'address');
        if (id) Object.assign(bo.supplier(id), { name, phone, address: address.trim() });
        else boDb.suppliers.push({ id: Math.max(0, ...boDb.suppliers.map((s) => s.id)) + 1, name, phone, address: address.trim(), active: true });
        boSave();
    },
    supplierStop(id) { bo.supplier(id).active = false; boSave(); },

    /* ---------- Luồng 7: phiếu mua ---------- */
    purchaseCreate({ supplierId, lines }) {
        const sup = bo.supplier(supplierId);
        boEnsure(sup, 'Chọn nhà cung cấp.', 'supplierId');
        boEnsure(sup.active, 'Nhà cung cấp đã ngừng hợp tác, không lập phiếu mới được.', 'supplierId');
        boEnsure(lines.length, 'Thêm ít nhất một dòng hàng.', 'lines');
        lines.forEach((l, i) => {
            const k = `l${i}-`;
            boEnsure(l.productId, 'Chọn sản phẩm.', k + 'product');
            boEnsure(l.weightKg > 0, 'Khối lượng phải lớn hơn 0.', k + 'weight');
            boEnsure(Number.isInteger(l.unitPrice) && l.unitPrice > 0, 'Đơn giá phải là số nguyên dương (đ/kg).', k + 'price');
            boEnsure(l.harvestDate, 'Chọn ngày thu hoạch.', k + 'harvest');
            boEnsure(l.harvestDate <= bo.today(), 'Ngày thu hoạch không được ở tương lai.', k + 'harvest');
            boEnsure(l.expiry, 'Chọn hạn dùng.', k + 'expiry');
            boEnsure(l.expiry > l.harvestDate, 'Hạn dùng phải sau ngày thu hoạch.', k + 'expiry');
        });
        const po = { id: Math.max(0, ...boDb.purchases.map((p) => p.id)) + 1, code: '', supplierId: sup.id, date: bo.today(), by: boUser(), lines: [] };
        boDb.counters.PM += 1;
        po.code = `PM-${String(boDb.counters.PM).padStart(4, '0')}`;
        const lineId0 = Math.max(0, ...boDb.purchases.flatMap((p) => p.lines.map((l) => l.id)));
        lines.forEach((l, i) => {
            boDb.counters.MN += 1;
            const lot = { id: Math.max(0, ...boDb.lots.map((x) => x.id)) + 1, code: `MN-${String(boDb.counters.MN).padStart(4, '0')}`, source: 'external', productId: Number(l.productId), supplierId: sup.id, purchaseLineId: lineId0 + i + 1, harvestDate: l.harvestDate, expiry: l.expiry, receivedKg: l.weightKg, passKg: null, packedKg: 0, wasteKg: 0, disposedKg: 0, costPerKg: l.unitPrice, locked: false };
            boDb.lots.push(lot);
            po.lines.push({ id: lineId0 + i + 1, productId: Number(l.productId), weightKg: l.weightKg, unitPrice: l.unitPrice, harvestDate: l.harvestDate, expiry: l.expiry, supplierLot: (l.supplierLot || '').trim(), lotId: lot.id, qc: false, passKg: null, failKg: null, reason: '' });
        });
        boDb.purchases.unshift(po);
        bo.addDoc('purchase_in', po.lines.map((l) => ({ item: bo.product(l.productId).name, lotCode: bo.lot(l.lotId).code, kg: l.weightKg })), `Phiếu mua ${po.code}`);
        boSave();
        return po;
    },
    qc(lineId, passKg, failKg, reason) {
        const po = boDb.purchases.find((p) => p.lines.some((l) => l.id === lineId)), line = po.lines.find((l) => l.id === lineId);
        boEnsure(!line.qc, 'Dòng này đã kiểm chất lượng, không kiểm lại được.', 'pass');
        boEnsure(Number.isFinite(passKg) && passKg >= 0, 'Khối lượng đạt phải từ 0 trở lên.', 'pass');
        boEnsure(Number.isFinite(failKg) && failKg >= 0, 'Khối lượng không đạt phải từ 0 trở lên.', 'fail');
        boEnsure(passKg + failKg <= line.weightKg, `Đạt + không đạt (${boKg(passKg + failKg)}) vượt khối lượng nhập (${boKg(line.weightKg)}).`, 'pass');
        boEnsure(failKg === 0 || (reason || '').trim(), 'Nhập lý do không đạt.', 'reason');
        Object.assign(line, { qc: true, passKg, failKg, reason: (reason || '').trim() });
        bo.lot(line.lotId).passKg = passKg;
        boSave();
    },

    /* ---------- Luồng 8: lô ---------- */
    lotCostSet(lotId, cost) {
        const l = bo.lot(lotId);
        boEnsure(l.source === 'harvest', 'Lô mua ngoài lấy giá nhập từ phiếu mua, không sửa được.', 'cost');
        cost = Number(cost);
        boEnsure(Number.isInteger(cost) && cost > 0, 'Giá nhập phải là số nguyên dương (đ/kg).', 'cost');
        l.costPerKg = cost;
        boSave();
    },

    /* ---------- Luồng 9: đóng gói, hao hụt ---------- */
    pack(lotId, variantId, qty) {
        const l = bo.lot(lotId), v = bo.variant(variantId);
        boEnsure(l, 'Chọn lô.', 'lotId');
        boEnsure(l.passKg !== null, 'Lô chưa kiểm chất lượng nên chưa đóng gói được.', 'lotId');
        boEnsure(l.passKg > 0, 'Lô không đạt chất lượng.', 'lotId');
        boEnsure(!l.locked, 'Lô đã bị khóa.', 'lotId');
        boEnsure(bo.daysLeft(l) >= 0, 'Lô đã quá hạn dùng.', 'lotId');
        boEnsure(v, 'Chọn SKU.', 'variantId');
        qty = Number(qty);
        boEnsure(Number.isInteger(qty) && qty >= 1, 'Số lượng phải là số nguyên từ 1 trở lên.', 'qty');
        const kg = qty * bo.weight(v), left = bo.rawLeft(l);
        boEnsure(kg <= left + 1e-9, `Vượt khối lượng còn đóng được của lô: còn ${boKg(left)}, tối đa ${Math.floor(left / bo.weight(v) + 1e-9)} gói ${v.sku}.`, 'qty');
        l.packedKg += kg;
        bo.stockRow(variantId, lotId, true).onHand += qty;
        const d = bo.addDoc('packing', [{ variantId, item: v.sku, lotCode: l.code, qty, kg }]);
        boSave();
        return d;
    },
    waste(lotId, kg, reason) {
        const l = bo.lot(lotId);
        boEnsure(l, 'Chọn lô.', 'lotId');
        boEnsure(l.passKg > 0, 'Chỉ ghi hao hụt cho lô đã đạt.', 'lotId');
        kg = Number(kg);
        boEnsure(kg > 0, 'Khối lượng phải lớn hơn 0.', 'kg');
        boEnsure(kg <= bo.rawLeft(l) + 1e-9, `Vượt khối lượng còn của lô (${boKg(bo.rawLeft(l))}).`, 'kg');
        boEnsure((reason || '').trim(), 'Nhập lý do hao hụt.', 'reason');
        l.wasteKg += kg;
        const d = bo.addDoc('waste', [{ item: bo.product(l.productId).name, lotCode: l.code, kg }], reason.trim());
        boSave();
        return d;
    },

    /* ---------- Luồng 11: xuất kho ---------- */
    parseQr(code) {
        const [lotCode, sku] = (code || '').trim().toUpperCase().split('|');
        return { lotCode, sku };
    },
    scan(orderCode, lineId, code) {
        const o = bo.order(orderCode), ln = o.lines.find((l) => l.id === lineId), v = bo.variant(ln.variantId), cur = bo.lot(ln.lotId);
        const { lotCode, sku } = bo.parseQr(code);
        boEnsure(lotCode && sku, 'Mã QR không đúng định dạng (mã lô|SKU, ví dụ MN-0001|CAM-1KG).', 'scan' + lineId);
        boEnsure(sku === v.sku, `Sai SKU: tem là ${sku}, dòng này cần ${v.sku}.`, 'scan' + lineId);
        const lot = bo.lotByCode(lotCode);
        boEnsure(lot, `Không tìm thấy lô ${lotCode}.`, 'scan' + lineId);
        boEnsure(!lot.locked, `Lô ${lot.code} đã bị khóa, không được xuất.`, 'scan' + lineId);
        boEnsure(lot.id === cur.id, `Sai lô: tem là ${lot.code}, dòng này lấy từ lô ${cur.code}. Nếu lấy từ lô khác, bấm Đổi lô.`, 'scan' + lineId);
        ln.scanned = true;
        boSave();
    },
    // Lô thay thế hợp lệ: đủ tồn khả dụng, chưa khóa, còn hạn.
    altLots(orderCode, lineId) {
        const o = bo.order(orderCode), ln = o.lines.find((l) => l.id === lineId);
        return bo.stockRows().filter((r) => r.variantId === ln.variantId && r.lotId !== ln.lotId && !r.lot.locked && bo.daysLeft(r.lot) >= 0 && r.available >= ln.qty)
            .sort((a, b) => a.lot.expiry.localeCompare(b.lot.expiry));
    },
    changeLot(orderCode, lineId, newLotId, reason) {
        const o = bo.order(orderCode), ln = o.lines.find((l) => l.id === lineId), v = bo.variant(ln.variantId);
        boEnsure(newLotId, 'Chọn lô thay thế.', 'newLot');
        boEnsure(bo.altLots(orderCode, lineId).some((r) => r.lotId === Number(newLotId)), 'Lô này không còn đủ tồn hoặc đã hết hạn / bị khóa.', 'newLot');
        boEnsure((reason || '').trim(), 'Nhập lý do đổi lô.', 'reason');
        const oldCode = bo.lot(ln.lotId).code, newCode = bo.lot(newLotId).code;
        bo.addDoc('release', [{ variantId: v.id, item: v.sku, lotCode: oldCode, qty: ln.qty }], `Đổi lô đơn ${orderCode}: ${reason.trim()}`);
        bo.addDoc('reserve', [{ variantId: v.id, item: v.sku, lotCode: newCode, qty: ln.qty }], `Đổi lô đơn ${orderCode}: ${reason.trim()}`);
        Object.assign(ln, { lotId: Number(newLotId), scanned: false, changeReason: reason.trim() });
        boSave();
    },
    issueComplete(orderCode) {
        const o = bo.order(orderCode);
        boEnsure(o.status === 'confirmed', 'Đơn không còn ở trạng thái chờ xuất.');
        boEnsure(o.lines.every((l) => l.scanned), 'Còn dòng chưa đối chiếu QR.');
        o.lines.forEach((ln) => {
            const lot = bo.lot(ln.lotId), s = bo.stockRow(ln.variantId, ln.lotId);
            boEnsure(!lot.locked, `Lô ${lot.code} vừa bị khóa, đổi sang lô khác trước khi xuất.`);
            boEnsure(s && s.onHand >= ln.qty, `Lô ${lot.code} không đủ tồn để xuất.`);
        });
        const lines = o.lines.map((ln) => {
            const v = bo.variant(ln.variantId), lot = bo.lot(ln.lotId);
            bo.stockRow(ln.variantId, ln.lotId).onHand -= ln.qty;
            return { variantId: v.id, item: v.sku, productId: v.productId, lotCode: lot.code, qty: ln.qty, weightKg: bo.weight(v), kg: ln.qty * bo.weight(v), price: v.price ?? 0, costPerKg: lot.costPerKg ?? 0, returned: 0 };
        });
        o.status = 'shipped_out';
        const d = bo.addDoc('issue', lines, `Xuất cho đơn ${orderCode}`, { orderCode });
        boSave();
        return d;
    },

    /* ---------- Luồng 12: hủy, điều chỉnh ---------- */
    dispose(lotId, { mode, variantId, qty, kg, reason }) {
        const l = bo.lot(lotId);
        boEnsure(l, 'Chọn lô.', 'lotId');
        boEnsure((reason || '').trim(), 'Nhập lý do hủy.', 'reason');
        let line;
        if (mode === 'sku') {
            const s = bo.stockRow(Number(variantId), l.id), v = bo.variant(variantId);
            qty = Number(qty);
            boEnsure(s, 'Lô này không có tồn của SKU đã chọn.', 'variantId');
            boEnsure(Number.isInteger(qty) && qty >= 1, 'Số lượng phải là số nguyên từ 1 trở lên.', 'qty');
            const free = s.onHand - bo.reserved(v.id, l.id);
            boEnsure(qty <= free, `Không hủy vượt tồn: ${v.sku} của lô ${l.code} còn hủy được ${free}.`, 'qty');
            s.onHand -= qty;
            line = { variantId: v.id, item: v.sku, lotCode: l.code, qty, kg: qty * bo.weight(v) };
        } else {
            kg = Number(kg);
            boEnsure(kg > 0, 'Khối lượng phải lớn hơn 0.', 'kg');
            boEnsure(kg <= bo.rawLeft(l) + 1e-9, `Không hủy vượt tồn: lô ${l.code} còn ${boKg(bo.rawLeft(l))} nguyên liệu.`, 'kg');
            l.disposedKg += kg;
            line = { item: bo.product(l.productId).name, lotCode: l.code, kg };
        }
        const d = bo.addDoc('disposal', [line], reason.trim());
        boSave();
        return d;
    },
    adjust(variantId, lotId, counted, reason) {
        const v = bo.variant(variantId), l = bo.lot(lotId);
        boEnsure(v, 'Chọn SKU.', 'variantId');
        boEnsure(l, 'Chọn lô.', 'lotId');
        counted = Number(counted);
        boEnsure(Number.isInteger(counted) && counted >= 0, 'Số thực đếm phải là số nguyên từ 0 trở lên.', 'counted');
        const s = bo.stockRow(v.id, l.id) || { onHand: 0 }, diff = counted - s.onHand, held = bo.reserved(v.id, l.id);
        boEnsure(diff !== 0, 'Số thực đếm bằng tồn hệ thống, không có chênh lệch để điều chỉnh.', 'counted');
        boEnsure(counted >= held, `Số thực đếm nhỏ hơn số đang giữ cho đơn (${held}).`, 'counted');
        boEnsure((reason || '').trim(), 'Nhập lý do điều chỉnh.', 'reason');
        const before = s.onHand;
        bo.stockRow(v.id, l.id, true).onHand = counted;
        const d = bo.addDoc('adjust', [{ variantId: v.id, item: v.sku, lotCode: l.code, qty: diff, kg: diff * bo.weight(v) }], `Hệ thống ${before}, thực đếm ${counted}. ${reason.trim()}`);
        boSave();
        return d;
    },

    /* ---------- Luồng 13: hoàn về kho ---------- */
    issueDocs: () => boDb.docs.filter((d) => d.type === 'issue'),
    returnIn(docId, entries) { // entries: [{idx, received, good}]
        const issue = bo.doc(docId);
        boEnsure(issue, 'Chọn phiếu xuất.', 'docId');
        const take = entries.filter((e) => e.received > 0);
        boEnsure(take.length, 'Nhập số lượng thực nhận cho ít nhất một dòng.', 'docId');
        take.forEach((e) => {
            const ln = issue.lines[e.idx], room = ln.qty - ln.returned;
            boEnsure(Number.isInteger(e.received), 'Số lượng phải là số nguyên.', 'recv' + e.idx);
            boEnsure(e.received <= room, `Vượt lượng đã xuất: dòng này chỉ nhận thêm được ${room} (đã xuất ${ln.qty}, đã hoàn ${ln.returned}).`, 'recv' + e.idx);
        });
        const lines = [];
        take.forEach((e) => {
            const ln = issue.lines[e.idx];
            ln.returned += e.received;
            if (e.good) {
                const lot = bo.lotByCode(ln.lotCode);
                bo.stockRow(ln.variantId, lot.id, true).onHand += e.received;
                lines.push({ variantId: ln.variantId, item: ln.item, lotCode: ln.lotCode, qty: e.received, kg: e.received * ln.weightKg });
            }
        });
        const bad = take.filter((e) => !e.good).reduce((n, e) => n + e.received, 0);
        const d = lines.length ? bo.addDoc('return_in', lines, `Hoàn từ ${issue.code} (đơn ${issue.orderCode})`) : null;
        boSave();
        return { doc: d, good: lines.reduce((n, l) => n + l.qty, 0), bad };
    },

    /* ---------- Luồng 15: báo cáo ---------- */
    issueLines(from, to) {
        return bo.issueDocs().filter((d) => boYmdOf(d.at) >= from && boYmdOf(d.at) <= to)
            .flatMap((d) => d.lines.map((l) => ({ ...l, date: boYmdOf(d.at), docCode: d.code })));
    },
    reportProfit(from, to) {
        const by = {};
        bo.issueLines(from, to).forEach((l) => {
            const r = by[l.productId] ||= { name: bo.product(l.productId).name, kg: 0, revenue: 0, cogs: 0 };
            r.kg += l.kg; r.revenue += l.price * l.qty; r.cogs += l.costPerKg * l.kg;
        });
        return Object.values(by).map((r) => ({ ...r, profit: r.revenue - r.cogs, margin: r.revenue ? (r.revenue - r.cogs) / r.revenue : 0 })).sort((a, b) => b.profit - a.profit);
    },
    reportDaily(from, to) {
        const by = {};
        for (let d = new Date(from); boYmdOf(d) <= to; d.setDate(d.getDate() + 1)) by[boYmdOf(d)] = { date: boYmdOf(d), orders: 0, revenue: 0, cogs: 0 };
        const seen = {};
        bo.issueLines(from, to).forEach((l) => {
            const r = by[l.date];
            if (!seen[l.docCode]) { seen[l.docCode] = 1; r.orders += 1; }
            r.revenue += l.price * l.qty; r.cogs += l.costPerKg * l.kg;
        });
        return Object.values(by).map((r) => ({ ...r, profit: r.revenue - r.cogs })).reverse();
    },
    reportPrices(from, to) {
        const sold = bo.issueLines(from, to);
        return boDb.variants.map((v) => {
            const lots = boDb.lots.filter((l) => l.productId === v.productId && l.costPerKg != null && l.harvestDate >= from && l.harvestDate <= to);
            const kg = lots.reduce((n, l) => n + l.receivedKg, 0);
            const costKg = kg ? lots.reduce((n, l) => n + l.costPerKg * l.receivedKg, 0) / kg : null;
            const mine = sold.filter((l) => l.variantId === v.id), q = mine.reduce((n, l) => n + l.qty, 0);
            return { sku: v.sku, product: bo.product(v.productId).name, costKg, costSku: costKg === null ? null : costKg * bo.weight(v), price: v.price, soldAvg: q ? mine.reduce((n, l) => n + l.price * l.qty, 0) / q : null };
        });
    },

    /* ---------- Luồng 16: khóa lô hết hạn ---------- */
    expiredUnlocked: () => boDb.lots.filter((l) => !l.locked && l.expiry < bo.today()),
    runLockJob() {
        const lots = bo.expiredUnlocked();
        lots.forEach((l) => {
            l.locked = true; l.lockedAt = new Date().toISOString(); l.lockReason = 'Quá hạn dùng';
            bo.addDoc('lock', [{ item: `Lô ${l.code}`, lotCode: l.code, kg: bo.rawLeft(l) }], 'Quá hạn dùng', { by: 'Hệ thống (chạy tay bởi ' + boUser() + ')' });
        });
        boSave();
        return lots;
    }
};
