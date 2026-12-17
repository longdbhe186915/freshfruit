'use strict';
/*
 * Tổng quan cửa hàng (/shop-owner/tong-quan):
 * Nạp song song dữ liệu thật từ /api/quan-tri/doanh-thu (7 ngày), /don-hang, /san-pham, /ton-kho/san-pham.
 */
(() => {
    const vnYmd = (d) => new Date(d).toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
    const shiftYmd = (ymd, delta) => {
        const [y, m, d] = ymd.split('-').map(Number);
        return new Date(Date.UTC(y, m - 1, d + delta)).toISOString().slice(0, 10);
    };
    const shortDay = (ymd) => {
        const [, m, d] = ymd.split('-');
        return `${d}/${m}`;
    };
    const compactMoney = (v) => {
        const n = Number(v || 0);
        if (n >= 1e6) return `${(n / 1e6).toFixed(1).replace(/\.0$/, '')}tr`;
        if (n >= 1e3) return `${Math.round(n / 1e3)}k`;
        return `${Math.round(n)}`;
    };
    const weight = (kg) => (Number(kg) < 1 ? `${num(Number(kg) * 1000)} g` : `${num(kg)} kg`);

    async function readJson(url) {
        const r = await fetch(url, { headers: { Accept: 'application/json' } });
        if (r.redirected) throw new Error('Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.');
        const data = r.headers.get('Content-Type')?.includes('application/json') ? await r.json() : null;
        if (!r.ok || data === null) throw new Error(data?.message || 'Không tải được dữ liệu.');
        return data;
    }

    function renderBarChart(days, map) {
        const host = $('#dashBarChart');
        if (!host) return;
        const values = days.map((ymd) => ({
            ymd,
            label: shortDay(ymd),
            rev: Number(map.get(ymd)?.doanh_thu_thuan ?? 0)
        }));
        const max = Math.max(1, ...values.map((v) => v.rev));
        if (values.every((v) => v.rev === 0)) {
            host.innerHTML = '<div class="empty-state dash-empty-chart">Chưa có doanh thu phát sinh trong 7 ngày gần đây.</div>';
            return;
        }
        host.innerHTML = values.map((v) => {
            const pct = v.rev > 0 ? Math.max(8, Math.round((v.rev / max) * 100)) : 3;
            return `<div class="bar" title="${esc(v.label)}: ${esc(money(v.rev))}">
                <span class="dash-bar-val">${v.rev > 0 ? esc(compactMoney(v.rev)) : ''}</span>
                <div class="fill${v.rev === 0 ? ' is-zero' : ''}" data-height="${pct}"></div>
                <span class="cap">${esc(v.label)}</span>
            </div>`;
        }).join('');
    }

    function renderBestSellers(report) {
        const host = $('#dashBestSellers');
        if (!host) return;
        const rows = [...(report?.theo_san_pham || [])]
            .sort((a, b) => Number(b.doanh_thu_thuan || 0) - Number(a.doanh_thu_thuan || 0)
                || Number(b.so_luong_ban || 0) - Number(a.so_luong_ban || 0))
            .slice(0, 5);
        if (!rows.length) {
            host.innerHTML = '<div class="empty-state dash-mini-empty">Chưa có dữ liệu bán hàng 7 ngày qua.</div>';
            return;
        }
        host.innerHTML = rows.map((r, i) => `<div class="mini-item dash-mini-item">
            <span class="dash-rank">${i + 1}</span>
            <div class="grow">
                <strong>${esc(r.ten_hang)}</strong>
                <span class="small muted">${esc(r.sku || (r.loai_hang === 'combo' ? 'Combo' : ''))} · ${num(r.so_luong_ban)} đã bán</span>
            </div>
            <strong class="dash-mini-val">${money(r.doanh_thu_thuan)}</strong>
        </div>`).join('');
    }

    function renderRecentOrders(orders) {
        const host = $('#dashRecentOrders');
        if (!host) return;
        const rows = (orders || []).slice(0, 5);
        if (!rows.length) {
            host.innerHTML = '<tr><td colspan="4" class="empty-state">Chưa có đơn hàng nào.</td></tr>';
            return;
        }
        host.innerHTML = rows.map((o) => `<tr>
            <td><a class="dash-order-link" href="/shop-owner/don-hang">${esc(o.ma)}</a><div class="small muted">${o.ngay_dat ? esc(fmtDate(o.ngay_dat)) : ''}</div></td>
            <td>${esc(o.khach || o.nguoi_nhan || 'Khách hàng')}</td>
            <td class="num-col"><strong>${money(o.tong_tien)}</strong></td>
            <td>${typeof statusBadge === 'function' ? statusBadge(o.trang_thai) : `<span class="badge">${esc(o.trang_thai)}</span>`}</td>
        </tr>`).join('');
    }

    function renderLowStock(stock) {
        const host = $('#dashLowStock');
        if (!host) return;
        const alerts = (stock || [])
            .filter((s) => s.ton_thap || Number(s.tong_kg ?? 0) <= 0)
            .sort((a, b) => Number(a.tong_kg ?? 0) - Number(b.tong_kg ?? 0))
            .slice(0, 5);
        if (!alerts.length) {
            host.innerHTML = '<div class="empty-state dash-mini-empty">Tồn kho ổn định, chưa có sản phẩm dưới ngưỡng cảnh báo.</div>';
            return;
        }
        host.innerHTML = alerts.map((s) => {
            const out = Number(s.tong_kg ?? 0) <= 0;
            const thresholdText = s.nguong_kg != null ? `Ngưỡng: ${weight(s.nguong_kg)}` : 'Chưa đặt ngưỡng';
            return `<div class="mini-item dash-mini-item">
                <div class="grow">
                    <strong>${esc(s.ten_san_pham)}</strong>
                    <span class="small muted">Còn ${esc(weight(s.tong_kg ?? 0))} · ${esc(thresholdText)}</span>
                </div>
                <span class="badge badge-${out ? 'danger' : 'warning'}">${out ? 'Hết hàng' : 'Tồn thấp'}</span>
            </div>`;
        }).join('');
    }

    async function load() {
        const today = vnYmd(Date.now());
        const from = shiftYmd(today, -6);
        const days = Array.from({ length: 7 }, (_, i) => shiftYmd(from, i));
        const periodEl = $('#dashPeriod');
        if (periodEl) periodEl.textContent = `${shortDay(from)} – ${shortDay(today)}`;

        const [repRes, ordRes, prodRes, stockRes] = await Promise.allSettled([
            readJson(`/api/quan-tri/doanh-thu?tu=${from}&den=${today}`),
            readJson('/api/quan-tri/don-hang'),
            readJson('/api/quan-tri/san-pham'),
            readJson('/api/quan-tri/ton-kho/san-pham')
        ]);

        if (repRes.status === 'fulfilled') {
            const rep = repRes.value;
            const dayMap = new Map((rep.theo_ngay || []).map((d) => [d.ngay, d]));
            const todayRev = Number(dayMap.get(today)?.doanh_thu_thuan ?? 0);
            const weekRev = Number(rep.tong?.doanh_thu_thuan ?? 0);
            $('#kpiRevenue').textContent = money(todayRev);
            $('#kpiRevenueSub').textContent = `Thuần 7 ngày: ${money(weekRev)}`;
            renderBarChart(days, dayMap);
            renderBestSellers(rep);
        } else {
            $('#kpiRevenue').textContent = '—';
            $('#kpiRevenueSub').textContent = repRes.reason?.message || 'Không tải được báo cáo';
            $('#dashBarChart').innerHTML = `<div class="empty-state text-danger">${esc(repRes.reason?.message || 'Lỗi tải dữ liệu')}</div>`;
            $('#dashBestSellers').innerHTML = `<div class="empty-state text-danger">${esc(repRes.reason?.message || 'Lỗi tải dữ liệu')}</div>`;
        }

        if (ordRes.status === 'fulfilled') {
            const orders = ordRes.value || [];
            const todayOrders = orders.filter((o) => o.ngay_dat && vnYmd(o.ngay_dat) === today).length;
            const pending = orders.filter((o) => o.trang_thai === 'pending_confirm').length;
            $('#kpiOrders').textContent = num(todayOrders);
            $('#kpiOrdersSub').textContent = `${pending} đơn chờ xác nhận`;
            renderRecentOrders(orders);
        } else {
            $('#kpiOrders').textContent = '—';
            $('#kpiOrdersSub').textContent = ordRes.reason?.message || 'Không tải được đơn hàng';
            $('#dashRecentOrders').innerHTML = `<tr><td colspan="4" class="empty-state text-danger">${esc(ordRes.reason?.message || 'Lỗi tải dữ liệu')}</td></tr>`;
        }

        if (prodRes.status === 'fulfilled') {
            const products = prodRes.value || [];
            const active = products.filter((p) => p.dang_ban).length;
            $('#kpiProducts').textContent = num(active);
            $('#kpiProductsSub').textContent = `Tổng ${products.length} sản phẩm`;
        } else {
            $('#kpiProducts').textContent = '—';
            $('#kpiProductsSub').textContent = prodRes.reason?.message || 'Không tải được sản phẩm';
        }

        if (stockRes.status === 'fulfilled') {
            const stock = stockRes.value || [];
            const low = stock.filter((s) => s.ton_thap).length;
            const out = stock.filter((s) => Number(s.tong_kg ?? 0) <= 0).length;
            $('#kpiLowStock').textContent = num(low);
            $('#kpiLowStockSub').textContent = `${out} sản phẩm hết hàng`;
            renderLowStock(stock);
        } else {
            $('#kpiLowStock').textContent = '—';
            $('#kpiLowStockSub').textContent = stockRes.reason?.message || 'Không tải được tồn kho';
            $('#dashLowStock').innerHTML = `<div class="empty-state text-danger">${esc(stockRes.reason?.message || 'Lỗi tải dữ liệu')}</div>`;
        }
    }

    $('#dashReload')?.addEventListener('click', load);
    load();
})();
