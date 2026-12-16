'use strict';
/*
 * Dashboard chủ shop: nối các API có sẵn, không thêm endpoint. Mỗi khối tải riêng, một API lỗi chỉ làm khối đó báo lỗi.
 *   GET /api/quan-tri/doanh-thu?tu&den -> doanh thu hôm nay, biểu đồ 7 ngày, sản phẩm bán chạy (theo_ngay, theo_san_pham)
 *   GET /api/quan-tri/don-hang         -> số đơn đặt hôm nay, 5 đơn mới nhất, số khách đã đặt hàng
 *   GET /api/quan-tri/san-pham         -> số sản phẩm đang bán
 *   GET /api/quan-tri/ton-kho/san-pham -> cảnh báo tồn thấp (ton_thap)
 * Doanh thu là doanh thu thuần của đơn đã giao theo giờ Asia/Ho_Chi_Minh, cùng số với trang Doanh thu.
 */
(() => {
    const VN = 'Asia/Ho_Chi_Minh';
    const dayKey = new Intl.DateTimeFormat('en-CA', { timeZone: VN }); // YYYY-MM-DD
    const get = (url) => fetch(url, { headers: { Accept: 'application/json' } }).then((r) => {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.json();
    });
    const set = (sel, html) => { const el = $(sel); if (el) el.innerHTML = html; };
    const failed = (sel, cols) => set(sel, cols
        ? `<tr><td colspan="${cols}" class="muted table-empty">Không tải được dữ liệu.</td></tr>`
        : '<p class="muted">Không tải được dữ liệu.</p>');

    const today = dayKey.format(new Date());
    // 7 ngày gần nhất gồm hôm nay, tính trên lịch (UTC chỉ để cộng trừ ngày, không đổi múi giờ).
    const days = Array.from({ length: 7 }, (_, i) => {
        const [y, m, d] = today.split('-').map(Number);
        return new Date(Date.UTC(y, m - 1, d - (6 - i))).toISOString().slice(0, 10);
    });

    const revenue = get(`/api/quan-tri/doanh-thu?tu=${days[0]}&den=${today}`);
    revenue.then((r) => {
        const byDay = new Map(r.theo_ngay.map((d) => [d.ngay, Number(d.doanh_thu_thuan)]));
        set('[data-stat="doanh-thu"]', money(byDay.get(today) || 0));
        renderBarChart($('[data-bar-chart]'), days.map((d) => ({ ngay: d, revenue: byDay.get(d) || 0 })), 'revenue',
            (d) => d.ngay.slice(8) + '/' + d.ngay.slice(5, 7));

        const top = r.theo_san_pham.filter((p) => p.key !== 'CHUA_PHAN_BO' && p.so_luong_ban > 0).slice(0, 5);
        set('[data-best-sellers]', top.length
            ? top.map((p) => `<div class="mini-item"><div class="grow"><strong>${esc(p.ten_hang)}</strong><span class="muted small">Đã bán ${p.so_luong_ban} trong 7 ngày</span></div><strong>${money(p.doanh_thu_hang)}</strong></div>`).join('')
            : '<p class="muted">Chưa có đơn giao thành công trong 7 ngày.</p>');
    }).catch(() => { failed('[data-bar-chart]'); failed('[data-best-sellers]'); set('[data-stat="doanh-thu"]', '—'); });

    get('/api/quan-tri/don-hang').then((orders) => {
        // API trả đơn mới nhất trước.
        set('[data-stat="don-hom-nay"]', orders.filter((o) => dayKey.format(new Date(o.ngay_dat)) === today).length);
        set('[data-stat="khach-hang"]', new Set(orders.map((o) => o.user_id)).size);
        set('[data-recent-orders]', orders.length
            ? orders.slice(0, 5).map((o) => `<tr><td><strong>${esc(o.ma)}</strong></td><td>${esc(o.khach)}</td><td>${money(o.tong_tien)}</td><td>${statusBadge(o.trang_thai)}</td></tr>`).join('')
            : '<tr><td colspan="4" class="muted table-empty">Chưa có đơn hàng.</td></tr>');
    }).catch(() => { failed('[data-recent-orders]', 4); set('[data-stat="don-hom-nay"]', '—'); set('[data-stat="khach-hang"]', '—'); });

    get('/api/quan-tri/san-pham').then((products) => {
        set('[data-stat="san-pham"]', products.filter((p) => p.dang_ban).length);
    }).catch(() => set('[data-stat="san-pham"]', '—'));

    get('/api/quan-tri/ton-kho/san-pham').then((rows) => {
        const low = rows.filter((p) => Number(p.ton_thap));
        set('[data-low-stock]', low.length
            ? low.map((p) => `<div class="mini-item"><div class="grow"><strong>${esc(p.ten_san_pham)}</strong><span class="muted small">Còn ${Number(p.tong_kg)} kg, ngưỡng ${Number(p.nguong_kg)} kg</span></div></div>`).join('')
            : '<p class="muted">Không có sản phẩm tồn thấp.</p>');
    }).catch(() => failed('[data-low-stock]'));
})();
