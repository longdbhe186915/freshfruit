'use strict';
/*
 * Màn thanh toán (templates/customer/checkout/thanh-toan.html).
 * LUỒNG:
 *   tải trang     -> GET /api/gio-hang, /api/ho-so/dia-chi, /api/ho-so/tuy-chon-giao-hang,
 *                    GET /api/ho-so/voucher, GET /api/ho-so/diem
 *   đổi lựa chọn  -> POST /api/dat-hang/tinh-tam  (server kiểm voucher/điểm rồi trả đủ con số)
 *   đặt hàng      -> POST /api/don-hang           (server tính lại lần cuối, giữ tồn, trừ điểm), nhận {id}
 *     COD         -> /dat-hang/thanh-cong?id=
 *     online      -> POST /api/thanh-toan/tao-link {don_hang_id} nhận {url} -> cổng giả lập;
 *                    tạo link lỗi thì về chi tiết đơn (đơn đã tạo, đang chờ thanh toán).
 * Khóa chống trùng sinh một lần mỗi lần mở trang: bấm đúp hay gửi lại không tạo thêm đơn.
 * Ngoài giờ mở cửa: tinh-tam / don-hang trả 409 errorCode STORE_CLOSED (message có giờ mở lại)
 *   -> hiện #ckClosed, tắt nút Đặt hàng; tính tạm thành công lại thì bật lại. Giỏ hàng không bị chặn.
 */
(() => {
    const idempotencyKey = (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random()).slice(0, 36);
    let items = [], addresses = [], options = { vung: [], khung_gio: [] }, selectedAddress = null;
    let wallets = [], pointSummary = { soDu: 0, vndMoiDiem: 1000, tranPhanTram: 20 };
    let storeClosed = false;

    const zoneOf = (addr) => options.vung.find((z) => z.id === addr?.vung_id);
    const selectedVoucher = () => Number($('#ckVoucher').value) || null;
    const selectedPoints = () => ($('#ckUsePoints').checked ? Math.max(0, Number($('#ckPoints').value) || 0) : 0);

    async function load() {
        [items, addresses, options, wallets, pointSummary] = await Promise.all([
            fetch('/api/gio-hang').then((r) => r.json()).then((gio) => gio.dong),
            fetch('/api/ho-so/dia-chi').then((r) => r.json()),
            fetch('/api/ho-so/tuy-chon-giao-hang').then((r) => r.json()),
            fetch('/api/ho-so/voucher').then((r) => (r.ok ? r.json() : [])),
            fetch('/api/ho-so/diem').then((r) => (r.ok ? r.json() : pointSummary))
        ]);
        selectedAddress = (addresses.find((a) => a.mac_dinh) || addresses[0] || {}).id ?? null;
        $('#addrZone').innerHTML = options.vung.map((z) => `<option value="${z.id}">${esc(z.ten)}</option>`).join('');
        drawAddresses();
        drawVouchers();
        drawPoints();
        drawDelivery();
    }

    function drawAddresses() {
        $('#addrList').innerHTML = addresses.length ? addresses.map((a) => `
            <label class="pay-option">
                <input type="radio" name="addr" value="${a.id}" ${a.id === selectedAddress ? 'checked' : ''}>
                <span><strong>${esc(a.ten_nguoi_nhan)} · ${esc(a.sdt)}</strong>${a.mac_dinh ? ' <span class="badge badge-info">Mặc định</span>' : ''}<br>
                <small class="muted">${esc(a.dia_chi)}, ${esc(a.ten_vung)}</small></span>
            </label>`).join('') : '<p class="muted">Chưa có địa chỉ. Hãy thêm địa chỉ giao hàng.</p>';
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
        if (!usable.length) $('#ckVoucher').innerHTML = '<option value="">Chưa có voucher dùng được cho đơn này</option>';
    }

    function drawPoints() {
        const { soDu, vndMoiDiem, tranPhanTram } = pointSummary;
        $('#ckPointHint').textContent = soDu > 0
            ? `Bạn có ${num(soDu)} điểm · 1 điểm = ${money(vndMoiDiem)} · tối đa ${tranPhanTram}% giá trị hàng.`
            : 'Bạn chưa có điểm. Hoàn tất đơn hàng để tích điểm.';
        $('#ckUsePoints').disabled = !soDu;
        const input = $('#ckPoints');
        input.max = soDu;
        input.disabled = !soDu || !$('#ckUsePoints').checked;
        if ($('#ckUsePoints').checked && Number(input.value) > soDu) input.value = soDu;
    }

    // Ngày giao sớm nhất theo số ngày chuẩn bị của vùng; vùng dùng khung giờ thì hiện danh sách khung.
    function drawDelivery() {
        const zone = zoneOf(addresses.find((a) => a.id === selectedAddress));
        const lead = zone ? zone.so_ngay_chuan_bi : 0;
        const days = Array.from({ length: 7 }, (_, i) => {
            const d = new Date(); d.setDate(d.getDate() + lead + i);
            return d.toLocaleDateString('sv-SE'); // yyyy-mm-dd theo giờ máy
        });
        $('#ckDate').innerHTML = days.map((d) => `<option value="${d}">${fmtDate(d)}</option>`).join('');
        const slots = $('#slotList');
        slots.innerHTML = zone && zone.dung_khung_gio ? options.khung_gio.map((s, i) => `
            <label class="pay-option"><input type="radio" name="slot" value="${s.id}" ${i === 0 ? 'checked' : ''}>
            <span>${esc(s.tu)} - ${esc(s.den)}</span></label>`).join('') : '<p class="muted small">Vùng này giao trong ngày, không cần chọn khung giờ.</p>';
        drawSummary(zone);
    }

    // Con số hiển thị luôn lấy từ /api/dat-hang/tinh-tam; khi chưa có (chưa chọn địa chỉ) thì ước tính tại chỗ.
    function drawSummary(zone) {
        const subtotal = items.reduce((s, l) => s + Number(l.gia_hien_tai) * l.so_luong, 0);
        let ship = zone ? Number(zone.phi_ship) : 0;
        if (zone && zone.mien_phi_tu != null && subtotal >= Number(zone.mien_phi_tu)) ship = 0;
        $('#ckItems').innerHTML = items.map((l) => `<div class="summary-row small"><span>${esc(l.ten)} × ${l.so_luong}</span><strong>${money(Number(l.gia_hien_tai) * l.so_luong)}</strong></div>`).join('')
            || '<p class="muted">Giỏ hàng đang trống.</p>';
        $('#ckSubtotal').textContent = money(subtotal);
        $('#ckShipping').textContent = !zone ? 'Chọn địa chỉ' : ship ? money(ship) : 'Miễn phí';
        $('#ckTotal').textContent = money(subtotal + ship);
        $('#placeOrder').disabled = storeClosed || !items.length;
        refreshQuote();
    }

    function showQuote(q) {
        $('#ckSubtotal').textContent = money(q.tamTinh);
        $('#ckShipping').textContent = Number(q.phiShip) ? money(q.phiShip) : 'Miễn phí';
        $('#ckVoucherRow').hidden = !Number(q.giamVoucher);
        $('#ckVoucherDiscount').textContent = '-' + money(q.giamVoucher);
        $('#ckPointsRow').hidden = !Number(q.giamDiem);
        $('#ckPointsDiscount').textContent = '-' + money(q.giamDiem);
        $('#ckTotal').textContent = money(q.tongTien);
        $('#ckPointNote').textContent = q.diemToiDa > 0
            ? `Đơn này dùng tối đa ${num(q.diemToiDa)} điểm.` : 'Đơn này chưa đủ điều kiện dùng điểm.';
        if ($('#ckUsePoints').checked) $('#ckPoints').max = Math.min(q.diemKhaDung, q.diemToiDa);
    }

    // message = câu server trả kèm giờ mở lại; null = cửa hàng đang mở.
    function setClosed(message) {
        storeClosed = Boolean(message);
        $('#ckClosed').hidden = !storeClosed;
        $('#ckClosed').textContent = message || '';
        $('#placeOrder').disabled = storeClosed || !items.length;
    }

    async function refreshQuote() {
        if (!selectedAddress || !items.length) return;
        try {
            const quote = await postJson('/api/dat-hang/tinh-tam', {
                dia_chi_id: selectedAddress, voucher_id: selectedVoucher(), diem_su_dung: selectedPoints()
            });
            showQuote(quote);
            setClosed(null);
        } catch (err) {
            if (err.data?.errorCode === 'STORE_CLOSED') return setClosed(err.message);
            // Voucher/điểm không hợp lệ: bỏ chọn để khách chọn lại, không chặn việc xem đơn.
            toast(err.message, 'error');
            if (err.data?.field === 'voucher_id') $('#ckVoucher').value = '';
            if (err.data?.field === 'diem_su_dung') { $('#ckUsePoints').checked = false; $('#ckPoints').value = 0; }
            drawPoints();
        }
    }

    document.addEventListener('change', (e) => {
        if (e.target.name === 'addr') { selectedAddress = Number(e.target.value); drawDelivery(); }
        if (e.target.id === 'ckVoucher') refreshQuote();
        if (e.target.id === 'ckUsePoints') {
            $('#ckPoints').disabled = !e.target.checked;
            $('#ckPoints').value = e.target.checked ? Math.min(Number($('#ckPoints').max) || 0, pointSummary.soDu) : 0;
            refreshQuote();
        }
        if (e.target.id === 'ckPoints') refreshQuote();
    });

    // Thêm địa chỉ mới rồi tải lại danh sách từ DB.
    $('#addAddress').addEventListener('click', () => openModal('addrModal'));
    $('#addrForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
            const created = await postJson('/api/ho-so/dia-chi', {
                ten_nguoi_nhan: $('#addrName').value.trim(), sdt: $('#addrPhone').value.trim(),
                dia_chi: $('#addrLine').value.trim(), vung_id: Number($('#addrZone').value)
            });
            if ($('#addrDefault').checked) await postJson(`/api/ho-so/dia-chi/${created.id}/mac-dinh`, undefined, 'PATCH');
            closeModalFrom($('#addrForm'));
            await load();
            selectedAddress = created.id;
            drawAddresses();
            drawDelivery();
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    $('#checkoutForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!selectedAddress) return toast('Hãy chọn hoặc thêm địa chỉ giao hàng.', 'error');
        const button = $('#placeOrder');
        button.disabled = true;
        try {
            const slot = $('input[name="slot"]:checked');
            const online = $('input[name="pay"]:checked').value === 'online';
            const order = await postJson('/api/don-hang', {
                dia_chi_id: selectedAddress, khung_gio_id: slot ? Number(slot.value) : null, ngay_giao: $('#ckDate').value,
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
            if (err.data?.errorCode === 'STORE_CLOSED') return setClosed(err.message);
            toast(err.message, 'error');
            button.disabled = false;
        }
    });

    load();
})();
