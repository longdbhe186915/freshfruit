const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const uiSource = fs.readFileSync('src/main/resources/static/js/shared/don-hang-ui.js', 'utf8');
const orderSource = fs.readFileSync('src/main/resources/static/js/customer/don-hang.js', 'utf8');
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const tickLoop = () => new Promise(setImmediate);

const STATUS = {
    pending_payment: { label: 'Chờ thanh toán', badge: 'warning' },
    pending_confirm: { label: 'Chờ xác nhận', badge: 'warning' },
    delivering: { label: 'Đang giao', badge: 'info' },
    delivered: { label: 'Đã giao', badge: 'success' },
    completed: { label: 'Hoàn tất', badge: 'success' },
    cancelled: { label: 'Đã hủy', badge: 'danger' },
    rejected: { label: 'Bị từ chối', badge: 'danger' },
    delivery_failed: { label: 'Giao thất bại, đã nhận hàng hoàn', badge: 'danger' }
};

const baseOrder = (overrides = {}) => ({
    id: 813,
    ma: 'DH-813',
    trang_thai: 'completed',
    phuong_thuc: 'cod',
    thanh_toan: 'paid',
    ngay_dat: '2026-12-16T05:00:00.000000Z',
    nguoi_nhan: 'Nguyễn Văn A',
    sdt: '0900000001',
    dia_chi: '12 Cầu Giấy',
    ten_vung: 'Cầu Giấy',
    tam_tinh: 150000,
    phi_ship: 0,
    giam_voucher: 0,
    giam_diem: 0,
    tong_tien: 150000,
    dong: [{ id: 1, ten: 'Cam sành', sku: 'CAM-1KG', so_luong: 1, don_gia: 150000, thanh_tien: 150000 }],
    lich_su: [{ trang_thai: 'delivered', thoi_diem: '2026-12-16T06:10:21.000000Z', nguoi_doi: 'Shipper' }],
    ...overrides
});

async function renderDetail({ order, responses = [], responseStatus = 200, nowMs = Date.parse('2026-12-16T06:15:00.000Z') } = {}) {
    let currentNow = nowMs;
    const nodes = new Map();
    const docListeners = {};
    const intervals = [];
    const timeouts = [];
    const fetches = [];
    const removedSelectors = new Set();
    let fetchIndex = 0;

    const makeNode = (selector) => {
        if (!nodes.has(selector)) {
            nodes.set(selector, {
                innerHTML: '',
                textContent: '',
                value: '',
                hidden: false,
                disabled: false,
                addEventListener(e, fn) { this[e] = fn; }
            });
        }
        return nodes.get(selector);
    };

    class FakeDate extends Date {
        constructor(...args) {
            super(args.length ? args[0] : currentNow);
        }
        static now() { return currentNow; }
        static parse(v) { return Date.parse(v); }
    }

    const ctx = {
        Date: FakeDate,
        Intl,
        Number,
        Array,
        Object,
        String,
        URLSearchParams,
        encodeURIComponent,
        STATUS,
        statusBadge: (s) => `<span class="badge">${esc((STATUS[s] || {}).label || s)}</span>`,
        $: makeNode,
        esc,
        money: (n) => `${n} đ`,
        khopTuKhoa: () => true,
        toast: () => {},
        openModal: () => {},
        closeModalFrom: () => {},
        postJson: async () => ({ ok: true }),
        location: { search: '', href: '' },
        sessionStorage: { getItem: () => null, setItem: () => {}, removeItem: () => {} },
        window: { dispatchEvent() {} },
        setInterval: (fn) => { intervals.push(fn); return intervals.length; },
        setTimeout: (fn, ms) => { timeouts.push({ fn, ms }); return timeouts.length; },
        clearTimeout: () => {},
        document: {
            body: { dataset: { page: 'ord-detail', orderId: String((order || responses[0]).id) } },
            visibilityState: 'visible',
            addEventListener(e, fn) { (docListeners[e] ||= []).push(fn); },
            querySelectorAll(sel) {
                if (sel === '[data-complaint-create]') {
                    return [{ remove() { removedSelectors.add('complaint-create'); } }];
                }
                return [];
            }
        },
        fetch: async (url) => {
            fetches.push(url);
            const payload = responses.length ? responses[Math.min(fetchIndex++, responses.length - 1)] : order;
            return { ok: responseStatus === 200, status: responseStatus, json: async () => payload };
        }
    };

    vm.runInNewContext(uiSource + '\n' + orderSource, ctx);
    await tickLoop();

    return {
        node: makeNode,
        fetches,
        removedSelectors,
        setNow(ms) { currentNow = ms; },
        runTick() { intervals.forEach((fn) => fn()); },
        async flushTimeouts() {
            const pending = timeouts.splice(0);
            for (const t of pending) await t.fn();
            await tickLoop();
        },
        async triggerVisible() {
            ctx.document.visibilityState = 'visible';
            for (const fn of (docListeners.visibilitychange || [])) fn();
            await tickLoop();
        },
        html() { return `${makeNode('#detailActions').innerHTML}\n${makeNode('#detailRoot').innerHTML}`; }
    };
}

test('undelivered order hides complaint window and create link', async () => {
    const p = await renderDetail({
        order: baseOrder({
            trang_thai: 'pending_confirm',
            khieu_nai: {
                so_gio: 48,
                giao_thanh_cong_luc: null,
                han_khieu_nai: null,
                hien_tai_luc: '2026-12-16T06:15:00.000000Z',
                trong_thoi_han: false,
                du_dieu_kien: false,
                trang_thai_thoi_han: 'CHUA_GIAO',
                ly_do: 'Bạn có thể gửi khiếu nại trong vòng 48 giờ kể từ khi đơn được giao thành công.',
                da_gui: []
            }
        })
    });
    const html = p.html();
    assert.doesNotMatch(html, /complaintWindowCard/);
    assert.ok(!html.includes('Hạn gửi khiếu nại'));
    assert.ok(!html.includes('Đã giao lúc'));
    assert.ok(!html.includes('/khieu-nai?don_id='));
});

test('completed orders show exact start, deadline in Vietnam time, and create button while in window', async () => {
    const order = baseOrder({
        trang_thai: 'completed',
        khieu_nai: {
            so_gio: 24,
            giao_thanh_cong_luc: '2026-12-16T06:10:21.000000Z',
            han_khieu_nai: '2026-12-17T06:10:21.000000Z',
            hien_tai_luc: '2026-12-16T06:15:00.000000Z',
            trong_thoi_han: true,
            du_dieu_kien: true,
            trang_thai_thoi_han: 'CON_HAN',
            ly_do: 'Thời hạn được tính từ khi giao thành công.',
            da_gui: []
        }
    });
    const p = await renderDetail({ order });
    const html = p.html();
    assert.match(html, /Còn thời hạn khiếu nại/);
    assert.match(html, /Đã giao lúc<\/span><strong>13:10:21 16\/12\/2026<\/strong>/);
    assert.match(html, /Hạn gửi khiếu nại<\/span><strong class="ord-deadline-value">13:10:21 17\/12\/2026<\/strong>/);
    assert.match(html, /Thời hạn được tính từ khi giao thành công\./);
    assert.ok(!p.node('#detailActions').innerHTML.includes('/khieu-nai?don_id='));
    assert.equal(html.match(/href="\/khieu-nai\?don_id=813"/g)?.length, 1);
});

test('expired order hides create button, explains reason, and keeps submitted claims viewable', async () => {
    const p = await renderDetail({
        order: baseOrder({
            trang_thai: 'completed',
            khieu_nai: {
                so_gio: 24,
                giao_thanh_cong_luc: '2026-12-16T06:10:21.000000Z',
                han_khieu_nai: '2026-12-17T06:10:21.000000Z',
                hien_tai_luc: '2026-12-17T06:15:00.000000Z',
                trong_thoi_han: false,
                du_dieu_kien: false,
                trang_thai_thoi_han: 'HET_HAN',
                ly_do: 'Đã hết thời hạn gửi khiếu nại mới.',
                da_gui: [{ id: 12, ly_do: '<script>x</script>', trang_thai: 'reviewing', tao_luc: '2026-12-16T07:00:00.000000Z' }]
            }
        })
    });
    const html = p.html();
    assert.match(html, /Đã hết thời hạn gửi khiếu nại mới\./);
    assert.match(html, /Hạn khiếu nại<\/span><strong>13:10:21 17\/12\/2026<\/strong>/);
    assert.ok(!html.includes('/khieu-nai?don_id='));
    assert.match(html, /Khiếu nại đã gửi đúng hạn vẫn tiếp tục được xử lý\./);
    assert.match(html, /href="\/khieu-nai\?id=12"/);
    assert.match(html, /Đang xem xét/);
    assert.ok(!html.includes('<script>'));
    assert.match(html, /&lt;script&gt;x&lt;\/script&gt;/);
});

test('cancelled, missing delivered history, and already-claimed orders follow backend status and reasons', async () => {
    const cancelled = await renderDetail({
        order: baseOrder({
            trang_thai: 'cancelled',
            khieu_nai: {
                so_gio: 24,
                giao_thanh_cong_luc: null,
                han_khieu_nai: null,
                trong_thoi_han: false,
                du_dieu_kien: false,
                trang_thai_thoi_han: 'KHONG_AP_DUNG',
                ly_do: 'Đơn hàng chưa từng giao thành công nên chưa đủ điều kiện khiếu nại sau nhận hàng.',
                da_gui: []
            }
        })
    });
    assert.doesNotMatch(cancelled.html(), /complaintWindowCard/);
    assert.ok(!cancelled.html().includes('/khieu-nai?don_id='));

    const missingHistory = await renderDetail({
        order: baseOrder({
            trang_thai: 'completed',
            lich_su: [{ trang_thai: 'pending_confirm', thoi_diem: '2026-12-16T05:00:00.000000Z', nguoi_doi: 'Hệ thống' }],
            khieu_nai: {
                so_gio: 24,
                giao_thanh_cong_luc: null,
                han_khieu_nai: null,
                trong_thoi_han: false,
                du_dieu_kien: false,
                trang_thai_thoi_han: 'CHUA_XAC_DINH',
                ly_do: 'Chưa xác định được thời hạn khiếu nại do thiếu mốc thời gian giao hàng thành công.',
                da_gui: []
            }
        })
    });
    const missingCard = missingHistory.html().match(/<section class="ord-card" id="complaintWindowCard">([\s\S]*?)<\/section>/)?.[1] || '';
    assert.match(missingCard, /Chưa xác định được thời hạn khiếu nại/);
    assert.ok(!missingCard.includes('16/12/2026'));
    assert.ok(!missingCard.includes('Đã giao lúc'));
    assert.ok(!missingCard.includes('Hạn gửi khiếu nại'));
    assert.ok(!missingHistory.html().includes('/khieu-nai?don_id='));

    const claimed = await renderDetail({
        order: baseOrder({
            trang_thai: 'completed',
            khieu_nai: {
                so_gio: 24,
                giao_thanh_cong_luc: '2026-12-16T06:10:21.000000Z',
                han_khieu_nai: '2026-12-17T06:10:21.000000Z',
                trong_thoi_han: true,
                du_dieu_kien: false,
                trang_thai_thoi_han: 'DA_CO_KHIEU_NAI',
                ly_do: 'Hàng trong đơn đã có khiếu nại đang xử lý hoặc đã được bồi thường, không thể gửi thêm khiếu nại mới.',
                da_gui: [{ id: 19, ly_do: 'missing', trang_thai: 'compensating', tao_luc: '2026-12-16T06:20:00.000000Z' }]
            }
        })
    });
    assert.match(claimed.html(), /đã có khiếu nại đang xử lý hoặc đã được bồi thường/);
    assert.ok(!claimed.html().includes('/khieu-nai?don_id='));
    assert.match(claimed.html(), /href="\/khieu-nai\?id=19"/);
});

test('open page honors exact <= boundary, updates when deadline passes, and refreshes on tab return', async () => {
    const deadlineIso = '2026-12-17T06:10:21.000000Z';
    const deadlineMs = Date.parse(deadlineIso);
    const inWindowOrder = baseOrder({
        khieu_nai: {
            so_gio: 24,
            giao_thanh_cong_luc: '2026-12-16T06:10:21.000000Z',
            han_khieu_nai: deadlineIso,
            hien_tai_luc: '2026-12-17T06:10:20.000000Z',
            trong_thoi_han: true,
            du_dieu_kien: true,
            trang_thai_thoi_han: 'CON_HAN',
            ly_do: 'Thời hạn được tính từ khi giao thành công.',
            da_gui: []
        }
    });
    const expiredOrder = baseOrder({
        khieu_nai: {
            so_gio: 24,
            giao_thanh_cong_luc: '2026-12-16T06:10:21.000000Z',
            han_khieu_nai: deadlineIso,
            hien_tai_luc: '2026-12-17T06:10:22.000000Z',
            trong_thoi_han: false,
            du_dieu_kien: false,
            trang_thai_thoi_han: 'HET_HAN',
            ly_do: 'Đã hết thời hạn gửi khiếu nại mới.',
            da_gui: []
        }
    });

    const p = await renderDetail({
        responses: [inWindowOrder, expiredOrder, expiredOrder],
        nowMs: Date.parse('2026-12-17T06:10:20.000Z')
    });
    assert.match(p.html(), /Còn thời hạn khiếu nại/);

    // At exact deadline (<=): still valid.
    p.setNow(deadlineMs);
    p.runTick();
    assert.equal(p.removedSelectors.has('complaint-create'), false);

    // 1ms past deadline (>): updates UI immediately and syncs with backend.
    p.setNow(deadlineMs + 1);
    p.runTick();
    assert.equal(p.removedSelectors.has('complaint-create'), true);
    assert.match(p.node('#complaintWindowCard').innerHTML, /Đã hết thời hạn gửi khiếu nại mới\./);
    await p.flushTimeouts();
    assert.equal(p.fetches.length, 2);

    // Returning to tab re-fetches from backend.
    p.setNow(deadlineMs + 5000);
    await p.triggerVisible();
    assert.equal(p.fetches.length, 3);
});

test('order detail renders Đánh giá only for completed unreviewed retail lines and shows Đã đánh giá when reviewed', async () => {
    const completed = baseOrder({
        trang_thai: 'completed',
        dong: [
            { id: 10, combo_id: null, ten: 'Táo Envy 1kg', sku: 'TAO-1KG', so_luong: 1, don_gia: 120000, thanh_tien: 120000, co_the_danh_gia: true, da_danh_gia: false },
            { id: 11, combo_id: null, ten: 'Cam Sành 1kg', sku: 'CAM-1KG', so_luong: 1, don_gia: 80000, thanh_tien: 80000, co_the_danh_gia: false, da_danh_gia: true },
            { id: 12, combo_id: 5, ten: 'Combo Sáng', sku: null, so_luong: 1, don_gia: 200000, thanh_tien: 200000, co_the_danh_gia: false, da_danh_gia: false }
        ]
    });
    const delivered = baseOrder({
        trang_thai: 'delivered',
        dong: [
            { id: 10, combo_id: null, ten: 'Táo Envy 1kg', sku: 'TAO-1KG', so_luong: 1, don_gia: 120000, thanh_tien: 120000, co_the_danh_gia: false, da_danh_gia: false }
        ]
    });

    const pCompleted = await renderDetail({ order: completed });
    assert.match(pCompleted.html(), /data-review-item="10"/);
    assert.match(pCompleted.html(), /Đã đánh giá/);
    assert.doesNotMatch(pCompleted.html(), /data-review-item="12"/);

    const pDelivered = await renderDetail({ order: delivered });
    assert.doesNotMatch(pDelivered.html(), /data-review-item=/);
});

test('API conflict shows load failure rather than claiming the order is missing', async () => {
    const p = await renderDetail({ order: baseOrder(), responseStatus: 409 });
    assert.match(p.html(), /Kh\u00f4ng t\u1ea3i \u0111\u01b0\u1ee3c/);
    assert.doesNotMatch(p.html(), /Kh\u00f4ng t\u00ecm th\u1ea5y/);
    assert.match(p.html(), /href="\/don-hang-cua-toi"/);
});
test('missing order still displays not-found message', async () => {
    const p = await renderDetail({ order: baseOrder(), responseStatus: 404 });
    assert.match(p.html(), /Kh\u00f4ng t\u00ecm th\u1ea5y/);
});

test('delivered order reveals complaint deadline only after receipt confirmation returns completed', async () => {
    const claim = {
        so_gio:24, giao_thanh_cong_luc:'2026-12-16T06:10:21Z', han_khieu_nai:'2026-12-17T06:10:21Z',
        hien_tai_luc:'2026-12-16T06:15:00Z', trong_thoi_han:true, du_dieu_kien:true,
        trang_thai_thoi_han:'CON_HAN', da_gui:[]
    };
    const p=await renderDetail({ responses:[baseOrder({trang_thai:'delivered',khieu_nai:claim}),baseOrder({trang_thai:'completed',khieu_nai:claim})] });
    assert.match(p.node('#detailActions').innerHTML,/id="receiveOrder"/);
    assert.doesNotMatch(p.html(),/complaintWindowCard|data-complaint-create/);
    await p.node('#receiveOrder').click();
    await tickLoop();
    assert.match(p.html(),/complaintWindowCard/);
    assert.match(p.html(),/data-complaint-create/);
    assert.match(p.html(),/13:10:21 17\/12\/2026/);
    assert.doesNotMatch(p.node('#detailActions').innerHTML,/id="receiveOrder"/);
});
