'use strict';

function initAddressForm(onChange) {
    let options = { tinh: [], xa_giao: [] };
    let editing = null;
    const lineInput = $('#addrLine');
    const deleteButton = $('#addrDelete');
    const submitButton = $('#addrSubmit');
    let saving = false;

    fetch('/api/ho-so/danh-muc-dia-chi')
        .then((response) => {
            if (!response.ok) throw new Error('Không tải được danh mục địa chỉ.');
            return response.json();
        })
        .then((data) => {
            options = data;
            $('#addrProvince').replaceChildren(new Option('Chọn tỉnh/thành phố', ''),
                ...options.tinh.map((p) => new Option(p.name, p.code)));
        })
        .catch((err) => toast(err.message, 'error'));

    function drawWards(code = '') {
        const province = $('#addrProvince').value;
        const wards = province === '1' ? options.xa_giao : [];
        const select = $('#addrWard');
        select.replaceChildren(new Option('Chọn phường/xã', ''),
            ...wards.map((w) => new Option(w.name, w.code)));
        select.value = code;
        select.disabled = !wards.length;
        $('#addrCoverage').textContent = province && !wards.length ? 'Chưa hỗ trợ giao hàng tại khu vực này.' : '';
        syncStreet();
    }

    function syncStreet() {
        const ward = $('#addrWard');
        lineInput.disabled = ward.disabled || !ward.value;
        submitButton.disabled = saving || lineInput.disabled;
    }

    function openAddress(address = null) {
        if (saving) return;
        if (!options.tinh.length) return toast('Chưa tải được danh mục địa chỉ.', 'error');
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
    $('#addrWard').addEventListener('change', syncStreet);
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
        syncStreet();
        deleteButton.disabled = busy;
    }

    $('#addAddress').addEventListener('click', () => openAddress());

    $('#addrForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (saving || lineInput.disabled) return;
        const line = lineInput.value.trim();
        if (!hasAddressDetails(line)) {
            lineInput.setCustomValidity('Nhập số nhà và tên đường hoặc tên thôn, xóm.');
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
            await onChange(address?.id ?? created.id);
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
                await onChange();
                toast('Đã xóa địa chỉ', 'success');
            } catch (err) {
                toast(err.message, 'error');
            } finally {
                setSaving(false);
            }
        });
    });

    return openAddress;
}
