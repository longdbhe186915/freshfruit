'use strict';
/*
 * Màn hồ sơ (templates/customer/account/ho-so.html).
 * LUỒNG: GET /api/ho-so -> điền họ tên, SĐT, email.
 *        PATCH /api/ho-so {ho_ten, sdt} -> lưu thông tin (email không gửi).
 *        POST /api/mat-khau/doi {mat_khau_cu, mat_khau_moi, xac_nhan} -> đổi mật khẩu.
 *        GET /api/ho-so/dia-chi, GET /api/ho-so/danh-muc-dia-chi,
 *        POST/PATCH/DELETE /api/ho-so/dia-chi[/{id}], PATCH .../mac-dinh.
 */
(() => {
    const get = (url) => fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tải được dữ liệu.'))));
    const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

    let addresses = [];
    let options = { tinh: [], xa_giao: [] };
    let editing = null;
    const lineInput = $('#addrLine');
    const deleteButton = $('#addrDelete');
    const submitButton = $('#addrSubmit');
    let saving = false;

    async function fillProfile() {
        const p = await get('/api/ho-so');
        $('#profileName').value = p.ho_ten || '';
        $('#profilePhone').value = p.sdt || '';
        $('#profileEmail').value = p.email || '';
    }

    function drawAddresses() {
        const host = $('#addrList');
        if (!addresses.length) {
            host.innerHTML = '<p class="muted">Chưa có địa chỉ.</p>';
            return;
        }
        host.innerHTML = `<div class="stack">${addresses.map((a) => `
            <div class="summary-list" data-addr-id="${a.id}">
                <div class="summary-row">
                    <span><strong>${esc(a.ten_nguoi_nhan)}</strong>${a.mac_dinh ? ' <span class="badge badge-info">Mặc định</span>' : ''}
                    <br><small class="muted">${esc(a.sdt)} · ${esc(a.ten_vung)}</small>
                    <br><small>${esc(a.dia_chi)}</small></span>
                    <span class="row row-wrap">
                        <button class="btn btn-outline btn-sm" type="button" data-addr-edit="${a.id}">Sửa</button>
                        ${a.mac_dinh ? '' : `<button class="btn btn-ghost btn-sm" type="button" data-addr-default="${a.id}">Đặt mặc định</button>`}
                    </span>
                </div>
            </div>`).join('')}</div>`;
    }

    async function loadAddresses() {
        [addresses, options] = await Promise.all([
            get('/api/ho-so/dia-chi'),
            get('/api/ho-so/danh-muc-dia-chi')
        ]);
        $('#addrProvince').replaceChildren(new Option('Chọn tỉnh hoặc thành phố', ''),
            ...options.tinh.map((p) => new Option(p.name, p.code)));
        drawAddresses();
    }

    function drawWards(code = '') {
        const province = $('#addrProvince').value;
        const wards = province === '1' ? options.xa_giao : [];
        const select = $('#addrWard');
        select.replaceChildren(new Option('Chọn xã, phường hoặc đặc khu', ''),
            ...wards.map((w) => new Option(w.name, w.code)));
        select.value = code;
        select.disabled = !wards.length;
        submitButton.disabled = saving || !wards.length;
        $('#addrCoverage').textContent = !province ? 'Chọn tỉnh hoặc thành phố trước.'
            : wards.length ? 'Chỉ hiển thị địa bàn đang giao.' : 'Chưa hỗ trợ giao hàng tại khu vực này.';
    }

    function openAddress(address = null) {
        if (saving) return;
        editing = address;
        $('#addrForm').reset();
        lineInput.setCustomValidity('');
        deleteButton.hidden = !address;
        $('#addrModalTitle').textContent = address ? 'Sửa địa chỉ giao hàng' : 'Thêm địa chỉ giao hàng';
        $('#addrDefault').disabled = Boolean(address?.mac_dinh);
        if (address) {
            $('#addrName').value = address.ten_nguoi_nhan;
            $('#addrPhone').value = address.sdt;
            const ward = options.xa_giao.find((w) => address.dia_chi.endsWith(`, ${w.name}, Hà Nội`));
            $('#addrProvince').value = ward ? '1' : '';
            $('#addrLine').value = ward ? address.dia_chi.slice(0, -(`, ${ward.name}, Hà Nội`).length) : address.dia_chi;
            $('#addrDefault').checked = Boolean(address.mac_dinh);
            drawWards(ward?.code || '');
        } else drawWards();
        openModal('addrModal');
    }
    $('#addrProvince').addEventListener('change', () => drawWards());
    lineInput.addEventListener('input', () => lineInput.setCustomValidity(''));

    function hasAddressDetails(line) {
        const text = boDau(line).trim().replace(/\s+/g, ' ');
        if (/^(thon|xom|ap|ban|lang) [a-z]{2,}/.test(text)) return true;
        if (!/\d/.test(text)) return false;
        const name = text.replace(/\b(so|nha|ngo|ngach|hem|duong|pho|thon|xom|ap|ban)\b/g, ' ');
        return /\b[a-z]{2,}\b/.test(name) || /\d.*\b(duong|pho) (so )?\d+/.test(text);
    }

    function setSaving(busy) {
        saving = busy;
        submitButton.disabled = busy || $('#addrWard').disabled;
        deleteButton.disabled = busy;
    }

    $('#profileSave').addEventListener('click', async () => {
        try {
            await postJson('/api/ho-so', { ho_ten: $('#profileName').value.trim(), sdt: $('#profilePhone').value.trim() }, 'PATCH');
            toast('Đã lưu thông tin cá nhân', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    $('#passwordSave').addEventListener('click', async () => {
        try {
            await postJson('/api/mat-khau/doi', {
                mat_khau_cu: $('#currentPassword').value,
                mat_khau_moi: $('#profileNewPassword').value,
                xac_nhan: $('#profileConfirmPassword').value
            });
            $('#currentPassword').value = '';
            $('#profileNewPassword').value = '';
            $('#profileConfirmPassword').value = '';
            toast('Đã đổi mật khẩu', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    $('#addAddress').addEventListener('click', () => {
        if (!options.tinh.length) return toast('Chưa tải được danh mục địa chỉ.', 'error');
        openAddress();
    });

    $('#addrForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (saving) return;
        const line = lineInput.value.trim();
        if (!hasAddressDetails(line)) {
            lineInput.setCustomValidity('Nhập cả số nhà và tên đường (ví dụ: 12 Phố Huế) hoặc tên thôn, xóm.');
            lineInput.reportValidity();
            return;
        }
        setSaving(true);
        try {
            const address = editing;
            const created = await postJson('/api/ho-so/dia-chi' + (address ? `/${address.id}` : ''), {
                ten_nguoi_nhan: $('#addrName').value.trim(),
                sdt: $('#addrPhone').value.trim(),
                dia_chi: line,
                tinh_ma: $('#addrProvince').value,
                xa_ma: $('#addrWard').value
            }, address ? 'PATCH' : 'POST');
            if (!address) editing = { id: created.id };
            if ($('#addrDefault').checked && !address?.mac_dinh) {
                await postJson(`/api/ho-so/dia-chi/${address?.id ?? created.id}/mac-dinh`, undefined, 'PATCH');
            }
            closeModalFrom($('#addrForm'));
            await loadAddresses();
            toast(address ? 'Đã sửa địa chỉ' : 'Đã thêm địa chỉ', 'success');
        } catch (err) {
            toast(err.message, 'error');
        } finally {
            setSaving(false);
        }
    });

    deleteButton.addEventListener('click', () => {
        if (saving || !editing) return;
        const address = editing;
        openConfirm(`Xóa địa chỉ nhận hàng “${address.dia_chi}”?`, async () => {
            if (saving || editing !== address) return;
            setSaving(true);
            try {
                await postJson(`/api/ho-so/dia-chi/${address.id}`, undefined, 'DELETE');
                editing = null;
                closeModalFrom($('#addrForm'));
                await loadAddresses();
                toast('Đã xóa địa chỉ', 'success');
            } catch (err) {
                toast(err.message, 'error');
            } finally {
                setSaving(false);
            }
        });
    });

    $('#addrList').addEventListener('click', async (e) => {
        const edit = e.target.closest('[data-addr-edit]');
        if (edit) {
            openAddress(addresses.find((a) => String(a.id) === edit.dataset.addrEdit));
            return;
        }
        const def = e.target.closest('[data-addr-default]');
        try {
            if (def) {
                await postJson(`/api/ho-so/dia-chi/${def.dataset.addrDefault}/mac-dinh`, undefined, 'PATCH');
                await loadAddresses();
                toast('Đã đặt địa chỉ mặc định', 'success');
            }
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    Promise.all([fillProfile(), loadAddresses()]).catch((err) => toast(err.message, 'error'));
})();
