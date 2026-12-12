'use strict';
/*
 * Màn thanh toán (templates/customer/checkout/thanh-toan.html).
 * LUỒNG: tải trang -> GET /api/gio-hang, /api/ho-so/dia-chi, /api/ho-so/tuy-chon-giao-hang -> chọn địa chỉ, ngày, khung giờ.
 * Thêm địa chỉ: POST /api/ho-so/dia-chi. Bấm Đặt hàng: POST /api/don-hang (DonHangController -> DonHangService),
 * server kiểm giá, tồn, khung giờ rồi giữ hàng; thành công thì chuyển sang /dat-hang/thanh-cong?id=...
 * Khóa chống trùng sinh một lần mỗi lần mở trang, bấm đúp hay gửi lại không tạo thêm đơn.
 */
(() => {
    const idempotencyKey = (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random()).slice(0, 36);
    let items = [], addresses = [], options = { vung: [], khung_gio: [] }, selectedAddress = null;

    const zoneOf = (addr) => options.vung.find((z) => z.id === addr?.vung_id);

    async function load() {
        [items, addresses, options] = await Promise.all([
            fetch('/api/gio-hang').then((r) => r.json()),
            fetch('/api/ho-so/dia-chi').then((r) => r.json()),
            fetch('/api/ho-so/tuy-chon-giao-hang').then((r) => r.json())
        ]);
        selectedAddress = (addresses.find((a) => a.mac_dinh) || addresses[0] || {}).id ?? null;
        $('#addrZone').innerHTML = options.vung.map((z) => `<option value="${z.id}">${esc(z.ten)}</option>`).join('');
        drawAddresses();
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

    function drawSummary(zone) {
        const subtotal = items.reduce((s, l) => s + Number(l.gia_hien_tai) * l.so_luong, 0);
        let ship = zone ? Number(zone.phi_ship) : 0;
        if (zone && zone.mien_phi_tu != null && subtotal >= Number(zone.mien_phi_tu)) ship = 0;
        $('#ckItems').innerHTML = items.map((l) => `<div class="summary-row small"><span>${esc(l.ten)} × ${l.so_luong}</span><strong>${money(Number(l.gia_hien_tai) * l.so_luong)}</strong></div>`).join('')
            || '<p class="muted">Giỏ hàng đang trống.</p>';
        $('#ckSubtotal').textContent = money(subtotal);
        $('#ckShipping').textContent = !zone ? 'Chọn địa chỉ' : ship ? money(ship) : 'Miễn phí';
        $('#ckTotal').textContent = money(subtotal + ship);
        $('#placeOrder').disabled = !items.length;
    }

    document.addEventListener('change', (e) => {
        if (e.target.name === 'addr') { selectedAddress = Number(e.target.value); drawDelivery(); }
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
            const order = await postJson('/api/don-hang', {
                dia_chi_id: selectedAddress, khung_gio_id: slot ? Number(slot.value) : null, ngay_giao: $('#ckDate').value,
                phuong_thuc: $('input[name="pay"]:checked').value, khoa_chong_trung: idempotencyKey
            });
            location.href = `/dat-hang/thanh-cong?id=${order.id}`;
        } catch (err) {
            toast(err.message, 'error');
            button.disabled = false;
        }
    });

    load();
})();
