package com.hostyourevent.dtos;

public class AddressResponse {

    private final Long id;
    private final String street;
    private final String city;
    private final String state;
    private final String country;
    private final String pincode;
    private final String email;
    private final String phone;
    private final Double latitude;
    private final Double longitude;

    public AddressResponse(
            Long id,
            String street,
            String city,
            String state,
            String country,
            String pincode,
            String email,
            String phone,
            Double latitude,
            Double longitude) {
        this.id = id;
        this.street = street;
        this.city = city;
        this.state = state;
        this.country = country;
        this.pincode = pincode;
        this.email = email;
        this.phone = phone;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public Long getId() {
        return id;
    }

    public String getStreet() {
        return street;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getCountry() {
        return country;
    }

    public String getPincode() {
        return pincode;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }
}
