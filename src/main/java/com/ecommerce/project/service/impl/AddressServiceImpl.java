package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Address;
import com.ecommerce.project.entity.User;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.AddressDTO;
import com.ecommerce.project.repository.AddressRepository;
import com.ecommerce.project.repository.UserRepository;
import com.ecommerce.project.service.AddressService;
import com.ecommerce.project.util.AuthUtil;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class AddressServiceImpl implements AddressService {
    private final AddressRepository addressRepository;
    private final ModelMapper modelMapper;
    private final AuthUtil  authUtil;
    private final UserRepository userRepository;
    @Override
    public AddressDTO createAddress(AddressDTO addressDTO) {
        User user = authUtil.loggedUser();
        Address address = modelMapper.map(addressDTO, Address.class);
        address.setAddressId(null); // never let the client overwrite an existing row
        List<Address> addressList = user.getAddresses();
        addressList.add(address);
        user.setAddresses(addressList);
        address.setUser(user);
        Address savedAddress = addressRepository.save(address);
        return modelMapper.map(savedAddress, AddressDTO.class);
    }

    /** The logged-in user's own addresses (empty list when they have none). */
    @Override
    public List<AddressDTO> getAddresses() {
        return toDtos(addressRepository.findAddressesByUserId(authUtil.loggedInUserId()));
    }

    @Override
    public AddressDTO getAddress(Long addressId) {
        return modelMapper.map(getAccessibleAddress(addressId, true), AddressDTO.class);
    }

    /** A user may list their own addresses; an admin may list anyone's. */
    @Override
    public List<AddressDTO> getAddressesByUser(Long userId) {
        if (!authUtil.isAdmin() && !authUtil.loggedInUserId().equals(userId)) {
            throw new AccessDeniedException("You can only view your own addresses");
        }
        return toDtos(addressRepository.findAddressesByUserId(userId));
    }

    @Override
    public AddressDTO updateAddress(AddressDTO addressDTO, Long addressId) {
        Address addressFromDb = getAccessibleAddress(addressId, false);

        addressFromDb.setBuildingName(addressDTO.getBuildingName());
        addressFromDb.setStreet(addressDTO.getStreet());
        addressFromDb.setCity(addressDTO.getCity());
        addressFromDb.setState(addressDTO.getState());
        addressFromDb.setCountry(addressDTO.getCountry());
        addressFromDb.setPinCode(addressDTO.getPinCode());

        addressFromDb = addressRepository.save(addressFromDb);
        return modelMapper.map(addressFromDb, AddressDTO.class);
    }

    @Override
    public void deleteAddress(Long addressId) {
        Address addressFromDb = getAccessibleAddress(addressId, false);

        User user =  addressFromDb.getUser();
        user.getAddresses().removeIf(address -> address.getAddressId().equals(addressId));
        userRepository.save(user);
        addressRepository.delete(addressFromDb);
    }

    /**
     * Loads an address the current user is allowed to touch: their own, or any address
     * when adminCanAccess is true and the caller is an admin. Someone else's address is
     * reported as "not found" so ids of other users' addresses can't be probed.
     */
    private Address getAccessibleAddress(Long addressId, boolean adminCanAccess) {
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));
        if (adminCanAccess && authUtil.isAdmin()) {
            return address;
        }
        Long ownerId = address.getUser() == null ? null : address.getUser().getUserId();
        if (!authUtil.loggedInUserId().equals(ownerId)) {
            throw new ResourceNotFoundException("Address", "id", addressId);
        }
        return address;
    }

    private List<AddressDTO> toDtos(List<Address> addresses) {
        return addresses.stream()
                .map(item -> modelMapper.map(item, AddressDTO.class))
                .toList();
    }
}
