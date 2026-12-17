'use strict';
/* GET chi tiết vận đơn: dùng chung cho field-staff, staff và shop-owner, chỉ đọc DB. */
(() => {
    const selected = new URLSearchParams(location.search).get('id');
    if (selected === null) return;
    const host = $('#ngocContent');
    const shop = document.body.dataset.admin === 'true';
    const endpoint = shop ? '/api/quan-tri/van-don/' : '/api/giao-hang/';
    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;
    const states = { created: 'Chờ phân công', assigned: 'Đã phân công', handed_over: 'Đã bàn giao',
        in_transit: 'Đang giao', delivered: 'Đã giao', failed: 'Giao thất bại', rescheduled: 'Hẹn giao lại',
        returning: 'Chờ hoàn kho', returned: 'Đã hoàn kho' };
    const failures = { customer_absent: 'Khách vắng mặt', wrong_address: 'Sai địa chỉ', refused: 'Khách từ chối nhận', other: 'Lý do khác' };
    const orderStates = { shipped_out: 'Đã xuất kho', delivering: 'Đang giao', delivered: 'Đã giao', completed: 'Hoàn tất', delivery_failed: 'Giao thất bại', cancelled: 'Đã hủy' };
    const payments = { unpaid: 'Chưa thanh toán', paid: 'Đã thanh toán', expired: 'Hết hạn thanh toán', refunded_outside: 'Đã hoàn tiền ngoài hệ thống' };
    const time = value => value ? new Date(value).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' }) : 'Chưa ghi nhận';
    const pair = (name, value) => `<div class="summary-row"><span>${esc(name)}</span><strong>${esc(value ?? 'Chưa có')}</strong></div>`;
    const proof = value => {
        try {
            const url = new URL(value, location.origin);
            if (!['http:', 'https:'].includes(url.protocol)) return '';
            return `<a href="${esc(url.href)}" target="_blank" rel="noopener noreferrer"><img class="ngoc-evidence" src="${esc(url.href)}" alt="Ảnh bằng chứng giao hàng" loading="lazy"></a>`;
        } catch { return ''; }
    };
    $('#ngocToolbar').hidden = true;
    $('#ngocStats').hidden = true;
    const tabsEl = $('#ngocTabs');
    if (tabsEl) tabsEl.hidden = true;
    const stagesEl = $('#ngocStages');
    if (stagesEl) stagesEl.hidden = true;
    $('#ngocActions').innerHTML = `<a class="btn btn-outline" href="${esc(location.pathname)}${new URLSearchParams(location.search).get('tab') === 'history' ? '?tab=history' : ''}">Quay lại danh sách</a>`;
    document.querySelector('.page-head h1').textContent = 'Chi tiết vận đơn';
    document.querySelector('.page-head p').textContent = 'Thông tin giao hàng và lịch sử các lần giao.';

    function render(data) {
        const s = data.van_don;
        document.querySelector('.page-head h1').textContent = `Vận đơn ${s.ma_van_don}`;
        const collected = data.lich_su.reduce((sum, a) => sum + Number(a.cod_thu || 0), 0);
        const tone = s.trang_thai === 'delivered' ? 'success' : ['failed', 'returned'].includes(s.trang_thai) ? 'danger' : ['rescheduled', 'returning'].includes(s.trang_thai) ? 'warning' : 'info';
        const statusLabel = states[s.trang_thai] || s.trang_thai;
        const slotText = s.khung_tu ? `${s.khung_tu} – ${s.khung_den}` : 'Không dùng khung giờ';

        const history = data.lich_su.map(a => {
            const label = a.ket_qua === 'success' ? 'Giao thành công' : a.ket_qua === 'failed' ? 'Giao thất bại' : 'Đang giao';
            const aTone = a.ket_qua === 'success' ? 'success' : a.ket_qua === 'failed' ? 'danger' : 'info';
            return `<article class="dd-attempt">
                <div class="dd-attempt-head">
                    <strong>Lần giao ${esc(a.lan_giao)}</strong>
                    <span class="badge badge-${aTone}">${label}</span>
                </div>
                <div class="summary-list dd-attempt-rows">
                    ${pair('Nhân viên giao', a.nhan_vien)}
                    ${pair('Bắt đầu', time(a.bat_dau))}
                    ${pair('Kết thúc', time(a.ket_thuc))}
                    ${a.ly_do_that_bai ? pair('Lý do thất bại', failures[a.ly_do_that_bai] || a.ly_do_that_bai) : ''}
                    ${a.cod_thu != null ? pair('COD thực thu', money(a.cod_thu)) : ''}
                </div>
                ${a.ghi_chu ? `<p class="ngoc-note dd-note">${esc(a.ghi_chu)}</p>` : ''}
                <div class="row row-wrap dd-proofs">${(a.anh || []).map(proof).join('') || '<span class="small muted">Chưa có ảnh bằng chứng.</span>'}</div>
            </article>`;
        }).join('');

        host.innerHTML = `<div class="dd-shell">
            <div class="dd-kpis">
                <div class="card dd-kpi">
                    <div class="dd-kpi-top"><span class="small muted">Trạng thái vận đơn</span><span class="dd-kpi-ico" aria-hidden="true">${icon('truck')}</span></div>
                    <div class="dd-kpi-val"><span class="badge badge-${tone}">${esc(statusLabel)}</span></div>
                    <span class="small muted">Đơn: ${esc(orderStates[s.trang_thai_don] || s.trang_thai_don)}</span>
                </div>
                <div class="card dd-kpi">
                    <div class="dd-kpi-top"><span class="small muted">${s.phuong_thuc === 'cod' ? 'Thu hộ (COD)' : 'Tổng đơn (Online)'}</span><span class="dd-kpi-ico is-amber" aria-hidden="true">${icon('coins')}</span></div>
                    <div class="dd-kpi-val dd-kpi-num">${money(s.tong_tien)}</div>
                    <span class="small muted">${esc(payments[s.thanh_toan] || s.thanh_toan)}${s.phuong_thuc === 'cod' ? ` · Đã thu: ${money(collected)}` : ''}</span>
                </div>
                <div class="card dd-kpi">
                    <div class="dd-kpi-top"><span class="small muted">Ngày giao dự kiến</span><span class="dd-kpi-ico is-green" aria-hidden="true">${icon('clipboard')}</span></div>
                    <div class="dd-kpi-val dd-kpi-num">${esc(fmtDate(s.ngay_giao))}</div>
                    <span class="small muted">${esc(slotText)}</span>
                </div>
                <div class="card dd-kpi">
                    <div class="dd-kpi-top"><span class="small muted">Nhân viên giao</span><span class="dd-kpi-ico" aria-hidden="true">${icon('users')}</span></div>
                    <div class="dd-kpi-val dd-kpi-text">${esc(s.nhan_vien || 'Chưa phân công')}</div>
                    <span class="small muted">Mã đơn: ${esc(s.ma_don)}</span>
                </div>
            </div>

            <div class="dd-grid">
                <div class="dd-col-main">
                    <section class="card">
                        <div class="card-header">
                            <h2 class="dd-card-title">${icon('box')}<span>Hàng trong đơn</span></h2>
                            <span class="badge">${data.dong_hang.length} dòng</span>
                        </div>
                        <div class="table-wrap">
                            <table class="data-table">
                                <thead><tr><th>Sản phẩm / Combo</th><th>SKU / Biến thể</th><th class="ta-right">SL</th><th class="ta-right">Đơn giá</th><th class="ta-right">Thực trả</th></tr></thead>
                                <tbody>${data.dong_hang.map(i => `<tr>
                                    <td><strong>${esc(i.ten)}</strong></td>
                                    <td class="small muted">${i.la_combo ? 'Combo' : `${esc(i.sku)} · ${esc(num(i.quy_cach))} ${esc(i.don_vi)}`}</td>
                                    <td class="ta-right">${esc(i.so_luong)}</td>
                                    <td class="ta-right nowrap">${money(i.don_gia)}</td>
                                    <td class="ta-right nowrap"><strong>${money(i.thuc_tra)}</strong></td>
                                </tr>`).join('') || '<tr><td colspan="5" class="empty-state">Chưa có dòng hàng.</td></tr>'}</tbody>
                            </table>
                        </div>
                    </section>

                    ${(s.yeu_cau_hoan_ly_do || s.yeu_cau_hoan_boi || s.yeu_cau_hoan_luc) ? `<section class="card">
                        <div class="card-header"><h2 class="dd-card-title">${icon('return')}<span>Yêu cầu hoàn kho</span></h2></div>
                        <div class="card-body"><div class="summary-list">${pair('Thời điểm yêu cầu', time(s.yeu_cau_hoan_luc))}${pair('Người yêu cầu', s.yeu_cau_hoan_boi)}${pair('Lý do hoàn kho', s.yeu_cau_hoan_ly_do)}</div></div>
                    </section>` : ''}

                    ${(data.lich_hen || []).length ? `<section class="card">
                        <div class="card-header"><h2 class="dd-card-title">${icon('refresh')}<span>Lịch sử hẹn giao lại</span></h2></div>
                        <div class="card-body dd-stack">${data.lich_hen.map(h => `<div class="summary-list dd-subcard">${pair('Hẹn sau lần giao', h.lan_giao)}${pair('Giờ hẹn (Việt Nam)', time(h.hen_lai_luc))}${pair('Lý do', h.ly_do)}${pair('Người hẹn', h.nguoi_hen)}</div>`).join('')}</div>
                    </section>` : ''}

                    ${s.nhan_hoan_luc ? `<section class="card">
                        <div class="card-header"><h2 class="dd-card-title">${icon('warehouse')}<span>Biên bản nhận hàng hoàn</span></h2></div>
                        <div class="card-body"><div class="summary-list">${pair('Kho nhận lúc', time(s.nhan_hoan_luc))}${pair('Người nhận', s.nhan_hoan_boi)}${pair('Ghi chú', s.nhan_hoan_ghi_chu)}</div></div>
                        <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU / Lô</th><th class="ta-right">Đã xuất</th><th class="ta-right">Thực nhận</th><th class="ta-right">Đạt</th><th class="ta-right">Hỏng</th><th class="ta-right">Thiếu</th></tr></thead><tbody>${(s.bien_ban_dong || []).map(d => `<tr><td>${esc(d.sku)} · ${esc(d.ma_lo)}</td><td class="ta-right">${esc(d.da_xuat)}</td><td class="ta-right">${esc(d.thuc_nhan)}</td><td class="ta-right">${esc(d.dat)}</td><td class="ta-right">${esc(d.hong)}</td><td class="ta-right">${esc(d.thieu)}</td></tr>`).join('')}</tbody></table></div>
                    </section>` : ''}

                    <section class="card">
                        <div class="card-header">
                            <h2 class="dd-card-title">${icon('truck')}<span>Lịch sử các lần giao</span></h2>
                            <span class="badge">${data.lich_su.length} lần</span>
                        </div>
                        <div class="card-body dd-stack">${history || '<div class="empty-state">Chưa có lần giao nào.</div>'}</div>
                    </section>
                </div>

                <aside class="dd-col-side">
                    <section class="card">
                        <div class="card-header"><h2 class="dd-card-title">${icon('users')}<span>Khách hàng &amp; Điểm giao</span></h2></div>
                        <div class="card-body">
                            <div class="summary-list">
                                ${pair('Người nhận', s.nguoi_nhan)}
                                <div class="summary-row"><span>Số điện thoại</span><strong><a class="dd-phone-link" href="tel:${esc(s.sdt)}">${esc(s.sdt)}</a></strong></div>
                                ${pair('Địa chỉ', s.dia_chi)}
                                ${pair('Vùng giao', s.ten_vung)}
                            </div>
                        </div>
                    </section>

                    <section class="card">
                        <div class="card-header"><h2 class="dd-card-title">${icon('clipboard')}<span>Thông tin giao hàng</span></h2></div>
                        <div class="card-body">
                            <div class="summary-list">
                                ${pair('Mã đơn hàng', s.ma_don)}
                                ${pair('Trạng thái đơn', orderStates[s.trang_thai_don] || s.trang_thai_don)}
                                ${pair('Phương thức', s.phuong_thuc === 'cod' ? 'Thanh toán khi nhận hàng (COD)' : 'Thanh toán online')}
                                ${pair('Thanh toán', payments[s.thanh_toan] || s.thanh_toan)}
                                ${pair('Tổng đơn', money(s.tong_tien))}
                                ${s.phuong_thuc === 'cod' ? pair('COD đã thu qua các lần giao', money(collected)) : ''}
                                ${pair('Phân công lúc', time(s.phan_cong_luc))}
                                ${pair('Bàn giao lúc', time(s.ban_giao_luc))}
                                ${s.hen_lai_luc ? pair('Hẹn giao lại', time(s.hen_lai_luc)) : ''}
                                ${s.hoan_kho_luc ? pair('Kho nhận hoàn', time(s.hoan_kho_luc)) : ''}
                            </div>
                        </div>
                    </section>
                </aside>
            </div>
        </div>`;
    }

    async function load() {
        host.innerHTML = '<div class="card empty-state" role="status">Đang tải chi tiết vận đơn...</div>';
        if (!/^[1-9]\d*$/.test(selected)) {
            host.innerHTML = '<div class="card empty-state" role="alert">Mã vận đơn không hợp lệ.</div>';
            return;
        }
        try {
            const response = await fetch(endpoint + encodeURIComponent(selected), { headers: { Accept: 'application/json' } });
            if (response.redirected) throw new Error('Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.');
            if (response.status === 404) throw new Error('Không tìm thấy vận đơn hoặc bạn không được phân công vận đơn này.');
            if (response.status === 403) throw new Error('Bạn không có quyền xem vận đơn này.');
            if (!response.ok) throw new Error('Không tải được chi tiết vận đơn.');
            render(await response.json());
        } catch (error) {
            host.innerHTML = `<div class="card empty-state"><p role="alert">${esc(error.message || 'Không kết nối được máy chủ.')}</p><button class="btn btn-outline mt-16" type="button" data-retry-shipment>Thử lại</button></div>`;
            $('[data-retry-shipment]', host).addEventListener('click', load);
        }
    }
    load();
})();
