const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync('src/main/resources/static/js/shop-owner/doanh-thu.js', 'utf8');
const escapeHtml = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const boDau = (s) => String(s ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase();

function createHarness(fetchImpl) {
    const nodes = new Map();
    const docListeners = {};
    const makeEl = (sel) => ({
        sel,
        innerHTML: '',
        textContent: '',
        value: '',
        hidden: false,
        dataset: {},
        classList: { toggle() {}, add() {}, remove() {} },
        listeners: {},
        addEventListener(ev, fn) { (this.listeners[ev] ||= []).push(fn); },
        scrollIntoView() {},
        closest() { return null; }
    });
    const node = (sel) => {
        if (!nodes.has(sel)) nodes.set(sel, makeEl(sel));
        return nodes.get(sel);
    };
    const presetButtons = ['today', '7', '30'].map((p) => {
        const b = makeEl(`[data-range-preset="${p}"]`);
        b.dataset.rangePreset = p;
        b.classList = {
            active: p === '30',
            toggle(cls, force) { this.active = force === undefined ? !this.active : Boolean(force); }
        };
        return b;
    });
    const toasts = [];
    const context = {
        URLSearchParams,
        Date,
        Intl,
        Number,
        String,
        Boolean,
        Array,
        Object,
        Math,
        fetch: fetchImpl,
        $: node,
        esc: escapeHtml,
        num: (n) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 3 }).format(n ?? 0),
        khopTuKhoa: (text, q) => !q || !String(q).trim() || boDau(text).includes(boDau(q).trim()),
        toast: (msg, type) => toasts.push({ msg, type }),
        document: {
            querySelector: node,
            querySelectorAll: (sel) => sel === '[data-range-preset]' ? presetButtons : [],
            addEventListener(ev, fn) { (docListeners[ev] ||= []).push(fn); }
        }
    };
    context.globalThis = context;
    vm.runInNewContext(source, context);
    return { context, node, docListeners, presetButtons, toasts };
}

test('reconciled costs are explained with original values in collapsed details', async () => {
    const empty = {};
    const payload = {
        bo_loc: {tu_ngay:'2026-12-01',den_ngay:'2026-12-16'},
        tong: empty, dong_tien: empty, van_chuyen: empty,
        canh_bao: {gia_von_da_doi_soat:[{
            ma_phieu:'PK-<test>',ma_lo:'LOT-1',sku:'FF-044-01',
            gia_von_goc:52500000,gia_von_doi_soat:52500
        }]}, theo_ngay:[],theo_san_pham:[],truy_vet:[]
    };
    const {node,docListeners} = createHarness(async () => ({
        ok:true,headers:{get:()=> 'application/json'},json:async()=>payload
    }));
    await Promise.all(docListeners.DOMContentLoaded.map(fn=>fn()));
    await new Promise(setImmediate);
    const warning = node('#reportWarnings').innerHTML;
    assert.match(warning, /<details/);
    assert.match(warning, /Đã đối soát giá vốn 1 dòng/);
    assert.match(warning, /52\.500\.000 đ/);
    assert.match(warning, /52\.500 đ/);
    assert.match(warning, /PK-&lt;test&gt;/);
    assert.doesNotMatch(warning, /Chưa đủ dữ liệu giá vốn/);
});

test('computePresetRange calculates Vietnam dates accurately across UTC midnight', () => {
    const { context } = createHarness(async () => ({ ok: true, headers: { get: () => 'application/json' }, json: async () => ({}) }));
    const { computePresetRange, vnd } = context.__doanhThuReportTestHooks;
    // 2026-12-15T18:00:00Z = 01:00 ngày 16/12/2026 ở Việt Nam
    const atVnDec16 = new Date('2026-12-15T18:00:00Z');
    assert.deepEqual({ ...computePresetRange('today', atVnDec16) }, { from: '2026-12-16', to: '2026-12-16' });
    assert.deepEqual({ ...computePresetRange('7', atVnDec16) }, { from: '2026-12-10', to: '2026-12-16' });
    assert.deepEqual({ ...computePresetRange('30', atVnDec16) }, { from: '2026-11-17', to: '2026-12-16' });
    assert.equal(vnd(150000), '150.000 đ');
});

test('renders real report cards, cashflow, shipping, warnings, daily, product and trace tables and retries cleanly on error', async () => {
    let failNext = true;
    const samplePayload = {
        bo_loc: { tu_ngay: '2026-12-01', den_ngay: '2026-12-16', mui_gio: 'Asia/Ho_Chi_Minh', shop_id: 1 },
        tong: {
            doanh_thu_hang: 150000,
            hoan_tien_hang: 50000,
            doanh_thu_thuan: 100000,
            gia_von: 80000,
            ton_that_hoan: 0,
            ton_that_kho: 0,
            ton_that_hang: 0,
            lai_lo_gop: 20000,
            lai_du_kien_sau_hoan: 20000,
            so_don_giao_thanh_cong: 1,
            hang_nhan_hoan_dat_gia_tri: 0,
            hang_dang_giao_gia_tri: 40000,
            hang_dang_giao_so_van_don: 1,
            ghi_chu_chi_phi: 'Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế'
        },
        dong_tien: {
            tien_thuc_thu: 175000,
            tien_thuc_thu_cod: 175000,
            tien_thuc_thu_online: 0,
            tien_thuc_hoan: 50000,
            tien_thuc_hoan_don_chua_giao: 0,
            cho_hoan: 0,
            cho_hoan_so_phieu: 0,
            cho_hoan_don_da_giao: 0,
            cho_hoan_don_chua_giao: 0,
            khach_tra_truoc_chua_giao: 300000,
            khach_tra_truoc_so_don: 1
        },
        van_chuyen: {
            phi_ship_thu_don_giao: 25000,
            phi_ship_thuc_thu: 25000,
            phi_ship_hoan: 0,
            phi_ship_rong: 25000,
            ghi_chu: 'Chỉ thống kê phí ship thu khách và hoàn khách; không phải lợi nhuận giao hàng vì hệ thống chưa có chi phí giao hàng thực tế.'
        },
        canh_bao: {
            co_canh_bao_gia_von: true,
            thieu_gia_von_thong_bao: 'Chưa đủ dữ liệu giá vốn',
            thieu_gia_von: [{ sku: 'FF-044-01', chi_tiet: 'Lệch hệ số 500g <script>' }],
            hoan_khac_ky: true,
            hoan_khac_ky_thong_bao: 'Kỳ này có hoàn tiền từ kỳ trước.',
            khieu_nai_cu_chua_co_phieu_hoan: [],
            lo_khoa_het_han_cho_huy: []
        },
        theo_ngay: [
            { ngay: '2026-12-15', so_don: 1, doanh_thu_hang: 150000, hoan_tien_hang: 50000, doanh_thu_thuan: 100000, gia_von: 80000, ton_that: 0, lai_lo_gop: 20000 }
        ],
        theo_san_pham: [
            { key: 'SKU:44', loai_hang: 'sku', sku: 'FF-044-01', ten_hang: 'Dâu tây (500 g)', so_luong_ban: 1, doanh_thu_hang: 150000, hoan_tien_hang: 50000, doanh_thu_thuan: 100000, gia_von: 80000, ton_that: 0, lai_lo_gop: 20000, canh_bao_gia_von: true }
        ],
        truy_vet: [
            { loai_su_kien: 'BAN_HANG', ngay: '2026-12-15', thoi_diem: '2026-12-15T03:00:00Z', don_id: 10, ma_don: 'DH-10', key: 'SKU:44', ten_hang: 'Dâu tây (500 g)', ma_lo: 'LOT-44', ma_phieu_kho: 'PK-10', phieu_hoan_id: null, ma_giao_dich_hoan: null, doanh_thu_hang: 150000, hoan_tien_hang: 0, gia_von: 80000, ton_that: 0, lai_lo_gop: 70000, canh_bao_gia_von: true, ghi_chu: 'SL 1' }
        ]
    };

    const { node, docListeners } = createHarness(async () => {
        if (failNext) {
            return { ok: false, redirected: false, headers: { get: () => 'application/json' }, json: async () => ({ message: 'Lỗi kết nối thử nghiệm' }) };
        }
        return { ok: true, redirected: false, headers: { get: () => 'application/json' }, json: async () => samplePayload };
    });

    await Promise.all((docListeners.DOMContentLoaded || []).map((fn) => fn()));
    await new Promise((r) => setTimeout(r, 10));
    assert.match(node('#reportStatus').innerHTML, /Thử lại/);
    assert.equal(node('#reportBody').hidden, true);

    failNext = false;
    await (docListeners.click || [])[0]({ target: { closest: (sel) => sel === '[data-report-retry]' ? {} : null } });
    await new Promise((r) => setTimeout(r, 10));

    assert.equal(node('#reportBody').hidden, false);
    assert.match(node('#reportWarnings').innerHTML, /Chưa đủ dữ liệu giá vốn/);
    assert.ok(!node('#reportWarnings').innerHTML.includes('<script>'));
    assert.match(node('#reportStats').innerHTML, /100\.000/);
    assert.match(node('#reportStats').innerHTML, /20\.000/);
    assert.match(node('#reportStats').innerHTML, /Chưa bao gồm chi phí vận hành/);
    assert.match(node('#reportCashflow').innerHTML, /Khách trả trước chưa giao/);
    assert.match(node('#reportShippingNote').textContent, /không phải lợi nhuận giao hàng/);
    assert.match(node('#reportProductWrap').innerHTML, /Dâu tây \(500 g\)/);
    assert.match(node('#reportTraceWrap').innerHTML, /DH-10/);
});
