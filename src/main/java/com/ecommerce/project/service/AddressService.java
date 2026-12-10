package com.ecommerce.project.service;

import com.ecommerce.project.payload.AddressDTO;

import java.util.List;

public interface AddressService {
    /** Adds an address for the logged-in user. */
    AddressDTO createAddress(AddressDTO addressDTO);
    List<AddressDTO> getAddresses();
    AddressDTO getAddress(Long addressId);
    List<AddressDTO> getAddressesByUser(Long userId);
    AddressDTO updateAddress(AddressDTO addressDTO, Long addressId);
    void  deleteAddress(Long addressId);
}
