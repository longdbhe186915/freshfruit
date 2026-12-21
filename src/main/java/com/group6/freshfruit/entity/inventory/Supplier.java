package com.group6.freshfruit.entity.inventory;

import jakarta.persistence.*;

/** Nhà cung cấp. Bảng suppliers. */
@Entity
@Table(name = "suppliers")
public class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id")
    private Long shopId;

    @Column(name = "name")
    private String name;

    @Column(name = "phone")
    private String phone;

    @Column(name = "address")
    private String address;

    @Column(name = "is_active")
    private boolean active;

    @Column(name = "contract_url")
    private String contractUrl;

    @Column(name = "contract_signed_on")
    private java.time.LocalDate contractSignedOn;

    @Column(name = "contract_valid_to")
    private java.time.LocalDate contractValidTo;

    public String getContractUrl() { return contractUrl; }
    public void setContractUrl(String contractUrl) { this.contractUrl = contractUrl; }
    public java.time.LocalDate getContractSignedOn() { return contractSignedOn; }
    public void setContractSignedOn(java.time.LocalDate contractSignedOn) { this.contractSignedOn = contractSignedOn; }
    public java.time.LocalDate getContractValidTo() { return contractValidTo; }
    public void setContractValidTo(java.time.LocalDate contractValidTo) { this.contractValidTo = contractValidTo; }
    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
