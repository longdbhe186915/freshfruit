'use strict';
/*
 * Màn thanh toán (templates/customer/checkout/thanh-toan.html).
 * LUỒNG:
 *   tải trang     -> GET /api/gio-hang, /api/ho-so/dia-chi, /api/ho-so/tuy-chon-giao-hang,
 *                    GET /api/ho-so/voucher, GET /api/ho-so/diem
 *   đổi lựa chọn  -> POST /api/dat-hang/tinh-tam {dia_chi_id, voucher_id, diem_su_dung}
 *                    (server kiểm voucher, điểm rồi trả đủ con số; phí ship kèm giai_thich lẻ/lô)
 *   đặt hàng      -> POST /api/don-hang           (server tính lại lần cuối, giữ tồn, trừ điểm), nhận {id}
 *     COD         -> /dat-hang/thanh-cong?id=
 *     online      -> POST /api/thanh-toan/tao-link {don_hang_id} nhận {url} -> trang thanh toán VNPay (/thanh-toan/vnpay?ma=);
 *                    tạo link lỗi thì về chi tiết đơn (đơn đã tạo, đang chờ thanh toán).
 * Khách không chọn ngày hay giờ giao, cửa hàng không có giờ đóng cửa: đặt được mọi lúc.
 * Khóa chống trùng sinh một lần mỗi lần mở trang: bấm đúp hay gửi lại không tạo thêm đơn.
 * Vùng giao của địa chỉ đã ngừng (lỗi field dia_chi_id): hiện #ckZoneNotice, tắt nút Đặt hàng tới khi chọn địa chỉ khác.
 * Vừa bấm "Mua lại" (customer/don-hang.js mở thẳng trang này): câu báo món không thêm được nằm ở sessionStorage ff_mua_lai_bao, hiện bằng toast rồi xóa.
 */
(() => {
    const idempotencyKey = (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random()).slice(0, 36);
    let items = [], addresses = [], options = { vung: [] }, selectedAddress = null;
    let wallets = [], pointSummary = { soDu: 0, vndMoiDiem: 1000, tranPhanTram: 20 };
    let zoneOff = false; // vùng giao của địa chỉ đang chọn đã ngừng

    const zoneOf = (addr) => options.vung.find((z) => z.id === addr?.vung_id);
    const selectedVoucher = () => Number($('#ckVoucher').value) || null;
    const selectedPoints = () => Math.max(0, Number($('#ckPoints').value) || 0);

    async function load() {
        const json = (r) => (r.ok ? r.json() : Promise.reject(new Error(String(r.status))));
        try {
            [items, addresses, options, wallets, pointSummary] = await Promise.all([
                fetch('/api/gio-hang').then(json).then((gio) => gio.dong),
                fetch('/api/ho-so/dia-chi').then(json),
                fetch('/api/ho-so/tuy-chon-giao-hang').then(json),
                fetch('/api/ho-so/voucher').then((r) => (r.ok ? r.json() : [])),
                fetch('/api/ho-so/diem').then((r) => (r.ok ? r.json() : pointSummary))
            ]);
        } catch {
            $('#placeOrder').disabled = true;
            return toast('Không tải được giỏ hàng hoặc địa chỉ. Vui lòng tải lại trang.', 'error');
        }
        selectedAddress = (addresses.find((a) => a.mac_dinh) || addresses[0] || {}).id ?? null;
        drawAddresses();
        drawVouchers();
        drawPoints();
        drawSummary();
    }

    let quoteVersion = 0;
    async function refreshPrices() {
        ++quoteVersion;
        $('#placeOrder').disabled = true;
        try {
            const response = await fetch('/api/gio-hang');
            if (!response.ok) throw new Error();
            const next = (await response.json()).dong;
            const voucher = selectedVoucher();
            items = next;
            drawVouchers();
            if (voucher) $('#ckVoucher').value = String(voucher);
            drawSummary();
            toast('Giá sản phẩm đã cập nhật. Vui lòng kiểm tra lại tổng tiền.');
        } catch {
            toast('Không cập nhật được giá. Vui lòng tải lại trang.', 'error');
        }
    }

    function drawAddresses() {
        $('#addrList').innerHTML = addresses.length ? addresses.map((a) => `
            <label class="ord-choice">
                <input type="radio" name="addr" value="${a.id}" ${a.id === selectedAddress ? 'checked' : ''}>
                <span><strong>${esc(a.ten_nguoi_nhan)} · ${esc(a.sdt)}${a.mac_dinh ? ' <span class="ord-tag">Mặc định</span>' : ''}</strong>
                <small>${esc(a.dia_chi)}, ${esc(a.ten_vung)}</small></span>
            </label>`).join('') : '<p class="muted small">Chưa có địa chỉ. Bấm "Thêm địa chỉ" để tạo địa chỉ giao hàng.</p>';
    }

    // Chỉ hiện voucher còn hiệu lực, còn lượt và đủ đơn tối thiểu theo tiền hàng hiện tại.
    function drawVouchers() {
        const subtotal = items.reduce((s, l) => s + Number(l.gia_hien_tai) * l.so_luong, 0);
        const usable = wallets.filter((v) => v.status_code === 'active' && v.da_dung < v.total_quantity
            && subtotal >= Number(v.min_order_value));
        $('#ckVoucher').innerHTML = '<option value="">Không dùng voucher</option>' + usable.map((v) => {
            const giam = v.discount_type_code === 'percent'
                ? `giảm ${Number(v.discount_value)}%${v.max_discount ? ' (tối đa ' + money(v.max_discount) + ')' : ''}`
                : `giảm ${money(v.discount_value)}`;
            return `<option value="${v.id}">${esc(v.code)} — ${esc(v.name)} · ${giam}</option>`;
        }).join('');
        if (!usable.length) $('#ckVoucher').innerHTML = '<option value="">Không dùng voucher</option>';
    }

    function drawPoints() {
        const { soDu, vndMoiDiem, tranPhanTram } = pointSummary;
        const available = Math.max(0, Number(soDu) || 0);
        $('#ckPointHint').textContent = soDu > 0
            ? `Bạn có ${num(soDu)} điểm · 1 điểm = ${money(vndMoiDiem)} · tối đa ${tranPhanTram}% giá trị hàng.`
            : soDu < 0
                ? `Bạn đang âm ${num(Math.abs(soDu))} điểm do thu hồi điểm từ đơn hoàn; hãy tích điểm để bù số âm.`
                : 'Bạn chưa có điểm. Hoàn tất đơn hàng để tích điểm.';
        const input = $('#ckPoints');
        input.max = available;
        input.disabled = available <= 0;
        if (Number(input.value) > available) input.value = available;
    }

    // Vùng giao của địa chỉ đã ngừng: một thông báo, tắt Đặt hàng. Chọn địa chỉ khác thì drawSummary() bật lại.
    function zoneClosed() {
        zoneOff = true;
        $('#ckZoneNotice').hidden = false;
        $('#ckZoneNotice').textContent = 'Vùng giao của địa chỉ này đã ngừng. Hãy chọn hoặc thêm địa chỉ khác.';
        $('#placeOrder').disabled = true;
    }

    // Con số hiển thị luôn lấy từ /api/dat-hang/tinh-tam; khi chưa có (chưa chọn địa chỉ) thì ước tính tại chỗ.
    function drawSummary() {
        schedulePriceRefresh(items, refreshPrices);
        const zone = zoneOf(addresses.find((a) => a.id === selectedAddress));
        zoneOff = false;
        $('#ckZoneNotice').hidden = true;
        const subtotal = items.reduce((s, l) => s + Number(l.gia_hien_tai) * l.so_luong, 0);
        let ship = zone ? Number(zone.phi_ship) : 0;
        if (zone && zone.mien_phi_tu != null && subtotal >= Number(zone.mien_phi_tu)) ship = 0;
        $('#ckItems').innerHTML = items.map((l) => `<div class="ord-line">
            <span class="ord-thumb" aria-hidden="true">${esc((l.ten || '?').trim().charAt(0).toUpperCase())}${l.anh ? `<img src="${esc(l.anh)}" alt="">` : ''}</span>
            <span class="ord-line-name">${esc(l.ten)}<small>${money(l.gia_hien_tai)} × ${l.so_luong}</small></span>
            <span class="ord-line-total">${money(Number(l.gia_hien_tai) * l.so_luong)}</span></div>`).join('')
            || '<p class="muted small">Giỏ hàng đang trống.</p>';
        $('#ckSubtotal').textContent = money(subtotal);
        $('#ckShipping').textContent = !zone ? 'Chọn địa chỉ' : ship ? money(ship) : 'Miễn phí';
        $('#ckLotRow').hidden = true;
        $('#ckFreeHint').hidden = true;
        $('#ckTotal').textContent = money(subtotal + ship);
        $('#placeOrder').disabled = !items.length;
        refreshQuote();
    }

    function showQuote(q) {
        $('#ckShipping').textContent = Number(q.phi_co_ban) ? money(q.phi_co_ban) : 'Miễn phí';
        $('#ckLotRow').hidden = !Number(q.phu_phi_lo);
        $('#ckLotFee').textContent = money(q.phu_phi_lo);
        $('#ckFreeHint').hidden = !(Number(q.con_thieu_de_mien_phi) > 0);
        $('#ckFreeHint').textContent = `Mua thêm ${money(q.con_thieu_de_mien_phi)} để được miễn phí giao hàng.`;
        $('#ckVoucherRow').hidden = !Number(q.giamVoucher);
        $('#ckVoucherDiscount').textContent = '-' + money(q.giamVoucher);
        $('#ckPointsRow').hidden = !Number(q.giamDiem);
        $('#ckPointsDiscount').textContent = '-' + money(q.giamDiem);
        $('#ckTotal').textContent = money(q.tongTien);
        $('#ckPointNote').textContent = q.diemToiDa > 0
            ? `Đơn này dùng tối đa ${num(q.diemToiDa)} điểm.` : 'Đơn này chưa đủ điều kiện dùng điểm.';
        const input = $('#ckPoints');
        const max = Math.min(q.diemKhaDung, q.diemToiDa);
        input.max = max;
        input.disabled = max <= 0;
        if (Number(input.value) > max) input.value = max;
    }

    async function refreshQuote() {
        if (!selectedAddress || !items.length) return;
        const forAddress = selectedAddress;
        const version = ++quoteVersion;
        try {
            const quote = await postJson('/api/dat-hang/tinh-tam', {
                dia_chi_id: forAddress, voucher_id: selectedVoucher(), diem_su_dung: selectedPoints()
            });
            if (version !== quoteVersion || forAddress !== selectedAddress) return;
            showQuote(quote);
        } catch (err) {
            if (version !== quoteVersion || forAddress !== selectedAddress) return;
            if (err.data?.field === 'dia_chi_id') return zoneClosed();
            // Voucher/điểm không hợp lệ: bỏ chọn để khách chọn lại, không chặn việc xem đơn.
            toast(err.message, 'error');
            if (err.data?.field === 'voucher_id') $('#ckVoucher').value = '';
            if (err.data?.field === 'diem_su_dung') $('#ckPoints').value = 0;
            drawPoints();
        }
    }

    document.addEventListener('change', (e) => {
        if (e.target.name === 'addr') { selectedAddress = Number(e.target.value); drawSummary(); }
        if (e.target.id === 'ckVoucher') refreshQuote();
        if (e.target.id === 'ckPoints') refreshQuote();
    });

    $('#ckPoints').addEventListener('input', () => {
        const input = $('#ckPoints');
        const value = Number(input.value) || 0;
        input.value = Math.max(0, Math.min(value, Number(input.max) || 0));
        refreshQuote();
    });

    initAddressForm(async (id) => {
        const response = await fetch('/api/ho-so/dia-chi');
        if (!response.ok) throw new Error('Đã lưu địa chỉ. Hãy tải lại trang để cập nhật danh sách.');
        addresses = await response.json();
        selectedAddress = id;
        drawAddresses();
        drawSummary();
    });

    $('#checkoutForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!selectedAddress) return toast('Hãy chọn hoặc thêm địa chỉ giao hàng.', 'error');
        if (zoneOff) return;
        const button = $('#placeOrder');
        button.disabled = true;
        try {
            const online = $('input[name="pay"]:checked').value === 'online';
            const order = await postJson('/api/don-hang', {
                dia_chi_id: selectedAddress,
                tam_tinh: items.reduce((sum, item) => sum + Number(item.gia_hien_tai) * item.so_luong, 0),
                phuong_thuc: $('input[name="pay"]:checked').value, khoa_chong_trung: idempotencyKey,
                voucher_id: selectedVoucher(), diem_su_dung: selectedPoints()
            });
            if (!online) { location.href = `/dat-hang/thanh-cong?id=${order.id}`; return; }
            try {
                location.href = (await postJson('/api/thanh-toan/tao-link', { don_hang_id: order.id })).url;
            } catch (linkErr) {
                toast(linkErr.message, 'error');
                location.href = `/don-hang-cua-toi/${order.id}`;
            }
        } catch (err) {
            if (err.data?.errorCode === 'PRICE_CHANGED') return refreshPrices();
            button.disabled = false;
            if (err.data?.field === 'dia_chi_id') return zoneClosed();
            toast(err.message, 'error');
        }
    });

    // Vừa bấm "Mua lại": báo các món không thêm được vào giỏ (don-hang.js để câu báo trong sessionStorage).
    // shortcut: giống DH.thumb và DH.baoMuaLai nhưng chép lại, vì ho-so.test.js nạp file này mà không nạp don-hang-ui.js.
    const baoMuaLai = sessionStorage.getItem('ff_mua_lai_bao');
    if (baoMuaLai) {
        sessionStorage.removeItem('ff_mua_lai_bao');
        toast(baoMuaLai, 'error');
    }
    load();
})();
