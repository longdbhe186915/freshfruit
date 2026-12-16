'use strict';
/* GET chi tiết vận đơn: dùng chung hai màn giao hàng, chỉ đọc DB. */
(() => {
    const selected = new URLSearchParams(location.search).get('id');
    if (selected === null) return;
    const host = $('#ngocContent');
    const shop = document.body.dataset.admin === 'true';
    const endpoint = shop ? '/api/quan-tri/van-don/' : '/api/giao-hang/';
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
    $('#ngocActions').innerHTML = `<a class="btn btn-outline" href="${esc(location.pathname)}${new URLSearchParams(location.search).get('tab') === 'history' ? '?tab=history' : ''}">Quay lại danh sách</a>`;
    document.querySelector('.page-head h1').textContent = 'Chi tiết vận đơn';
    document.querySelector('.page-head p').textContent = 'Thông tin giao hàng và lịch sử các lần giao.';

    function render(data) {
        const s = data.van_don;
        document.querySelector('.page-head h1').textContent = `Vận đơn ${s.ma_van_don}`;
        const collected = data.lich_su.reduce((sum, a) => sum + Number(a.cod_thu || 0), 0);
        const history = data.lich_su.map(a => {
            const label = a.ket_qua === 'success' ? 'Giao thành công' : a.ket_qua === 'failed' ? 'Giao thất bại' : 'Đang giao';
            return `<article class="card mt-16"><div class="card-header"><h3>Lần giao ${esc(a.lan_giao)}</h3><span class="badge badge-${a.ket_qua === 'success' ? 'success' : a.ket_qua === 'failed' ? 'danger' : 'info'}">${label}</span></div>
                <div class="card-body"><div class="summary-list">
                ${pair('Nhân viên giao', a.nhan_vien)}${pair('Bắt đầu', time(a.bat_dau))}${pair('Kết thúc', time(a.ket_thuc))}
                ${a.ly_do_that_bai ? pair('Lý do thất bại', failures[a.ly_do_that_bai] || a.ly_do_that_bai) : ''}
                ${a.cod_thu != null ? pair('COD thực thu', money(a.cod_thu)) : ''}</div>
                ${a.ghi_chu ? `<p class="ngoc-note mt-16">${esc(a.ghi_chu)}</p>` : ''}
                <div class="row row-wrap mt-16">${(a.anh || []).map(proof).join('') || '<span class="small muted">Chưa có ảnh bằng chứng.</span>'}</div></div></article>`;
        }).join('');
        const tone = s.trang_thai === 'delivered' ? 'success' : ['failed', 'returned'].includes(s.trang_thai) ? 'danger' : ['rescheduled', 'returning'].includes(s.trang_thai) ? 'warning' : 'info';
        host.innerHTML = `<section class="card"><div class="card-header"><h2>Thông tin giao hàng</h2><span class="badge badge-${tone}">${esc(states[s.trang_thai] || s.trang_thai)}</span></div>
            <div class="card-body"><div class="summary-list">${pair('Mã đơn hàng', s.ma_don)}${pair('Người nhận', s.nguoi_nhan)}${pair('Số điện thoại', s.sdt)}
            ${pair('Địa chỉ', s.dia_chi)}${pair('Vùng giao', s.ten_vung)}${pair('Ngày giao', fmtDate(s.ngay_giao))}
            ${pair('Khung giờ', s.khung_tu ? `${s.khung_tu} – ${s.khung_den}` : 'Không dùng khung giờ')}
            ${pair('Nhân viên được phân công', s.nhan_vien || 'Chưa phân công')}${pair('Trạng thái đơn', orderStates[s.trang_thai_don] || s.trang_thai_don)}
            ${pair('Phương thức', s.phuong_thuc === 'cod' ? 'Thanh toán khi nhận hàng (COD)' : 'Thanh toán online')}
            ${pair('Thanh toán', payments[s.thanh_toan] || s.thanh_toan)}${pair('Tổng đơn', money(s.tong_tien))}
            ${s.phuong_thuc === 'cod' ? pair('COD đã thu qua các lần giao', money(collected)) : ''}
            ${pair('Phân công lúc', time(s.phan_cong_luc))}${pair('Bàn giao lúc', time(s.ban_giao_luc))}
            ${s.hen_lai_luc ? pair('Hẹn giao lại', time(s.hen_lai_luc)) : ''}${s.hoan_kho_luc ? pair('Kho nhận hoàn', time(s.hoan_kho_luc)) : ''}</div></div></section>
            <section class="card mt-24"><div class="card-header"><h2>Hàng trong đơn</h2></div><div class="table-wrap"><table class="data-table">
            <thead><tr><th>Sản phẩm / Combo</th><th>SKU / Biến thể</th><th>Số lượng</th><th>Đơn giá</th><th>Thực trả</th></tr></thead><tbody>
            ${data.dong_hang.map(i => `<tr><td>${esc(i.ten)}</td><td>${i.la_combo ? 'Combo' : `${esc(i.sku)} · ${esc(num(i.quy_cach))} ${esc(i.don_vi)}`}</td><td>${esc(i.so_luong)}</td><td>${money(i.don_gia)}</td><td>${money(i.thuc_tra)}</td></tr>`).join('') || '<tr><td colspan="5">Chưa có dòng hàng.</td></tr>'}
            </tbody></table></div></section>
            ${(s.yeu_cau_hoan_ly_do || s.yeu_cau_hoan_boi || s.yeu_cau_hoan_luc) ? `<section class="card mt-24"><div class="card-header"><h2>Yêu cầu hoàn kho</h2></div><div class="card-body"><div class="summary-list">${pair('Thời điểm yêu cầu', time(s.yeu_cau_hoan_luc))}${pair('Người yêu cầu', s.yeu_cau_hoan_boi)}${pair('Lý do hoàn kho', s.yeu_cau_hoan_ly_do)}</div></div></section>` : ''}
            ${(data.lich_hen || []).length ? `<section class="card mt-24"><div class="card-header"><h2>Lịch sử hẹn giao lại</h2></div><div class="card-body">${data.lich_hen.map(h => `<div class="summary-list mt-16">${pair('Hẹn sau lần giao', h.lan_giao)}${pair('Giờ hẹn (Việt Nam)', time(h.hen_lai_luc))}${pair('Lý do', h.ly_do)}${pair('Người hẹn', h.nguoi_hen)}</div>`).join('')}</div></section>` : ''}
            ${s.nhan_hoan_luc ? `<section class="card mt-24"><div class="card-header"><h2>Biên bản nhận hàng hoàn</h2></div><div class="card-body"><div class="summary-list">${pair('Kho nhận lúc',time(s.nhan_hoan_luc))}${pair('Người nhận',s.nhan_hoan_boi)}${pair('Ghi chú',s.nhan_hoan_ghi_chu)}</div></div><div class="table-wrap"><table class="data-table"><thead><tr><th>SKU / Lô</th><th>Đã xuất</th><th>Thực nhận</th><th>Đạt</th><th>Hỏng</th><th>Thiếu</th></tr></thead><tbody>${(s.bien_ban_dong||[]).map(d=>`<tr><td>${esc(d.sku)} · ${esc(d.ma_lo)}</td><td>${esc(d.da_xuat)}</td><td>${esc(d.thuc_nhan)}</td><td>${esc(d.dat)}</td><td>${esc(d.hong)}</td><td>${esc(d.thieu)}</td></tr>`).join('')}</tbody></table></div></section>`:''}
            <section class="mt-24"><h2>Lịch sử các lần giao</h2>
            ${history || '<div class="card empty-state mt-16">Chưa có lần giao nào.</div>'}</section>`;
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
