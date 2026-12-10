package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Address;
import com.ecommerce.project.entity.Cart;
import com.ecommerce.project.entity.User;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.payload.StripePaymentDto;
import com.ecommerce.project.repository.CartRepository;
import com.ecommerce.project.service.CartService;
import com.ecommerce.project.service.StripePaymentService;
import com.ecommerce.project.util.AuthUtil;
import com.ecommerce.project.util.Money;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.CustomerSearchResult;
import com.stripe.model.PaymentIntent;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.CustomerSearchParams;
import com.stripe.param.PaymentIntentCreateParams;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class StripePaymentServiceImpl implements StripePaymentService {

    private final AuthUtil authUtil;
    private final CartRepository cartRepository;
    private final CartService cartService;

    @Value("${stripe.secret.key}")
    private String stripeToken;

    @PostConstruct
    public void init(){
        Stripe.apiKey = stripeToken;
    }

    @Override
    public PaymentIntent createPaymentIntent(StripePaymentDto stripePaymentDto) throws StripeException {
        User user = authUtil.loggedUser();
        Cart cart = cartRepository.findCartByEmail(user.getEmail());
        if (cart != null) {
            cartService.repriceCart(cart); // charge today's prices (promotions may have started or ended)
        }
        if (cart == null || cart.getCartItems().isEmpty() || !Money.isPositive(cart.getTotalPrice())) {
            throw new APIException("Your cart is empty.");
        }
        long amount = Money.toMinorUnits(cart.getTotalPrice());

        Customer customer = findOrCreateCustomer(user, stripePaymentDto);

        PaymentIntentCreateParams params  = PaymentIntentCreateParams.builder()
                .setAmount(amount)
                .setCurrency(CURRENCY)
                .setCustomer(customer.getId())
                .setDescription(stripePaymentDto.getDescription())
                .putMetadata(METADATA_EMAIL, user.getEmail())
                .setAutomaticPaymentMethods(
                        PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                .setEnabled(true)
                                .build()
                )
                .build();

        return PaymentIntent.create(params);
    }

    @Override
    public PaymentIntent retrievePaymentIntent(String paymentIntentId) throws StripeException {
        return PaymentIntent.retrieve(paymentIntentId);
    }

    private Customer findOrCreateCustomer(User user, StripePaymentDto dto) throws StripeException {
        String escapedEmail = user.getEmail().replace("\\", "\\\\").replace("'", "\\'");
        CustomerSearchResult customers = Customer.search(
                CustomerSearchParams.builder().setQuery("email:'" + escapedEmail + "'").build());
        if (!customers.getData().isEmpty()) {
            return customers.getData().getFirst();
        }

        CustomerCreateParams.Builder builder = CustomerCreateParams.builder()
                .setName(dto.getName() != null ? dto.getName() : user.getUserName())
                .setEmail(user.getEmail());
        Address address = dto.getAddress();
        if (address != null) {
            builder.setAddress(CustomerCreateParams.Address.builder()
                    .setLine1(address.getBuildingName())
                    .setLine2(address.getStreet())
                    .setCity(address.getCity())
                    .setState(address.getState())
                    .setPostalCode(address.getPinCode())
                    .setCountry(address.getCountry())
                    .build());
        }
        return Customer.create(builder.build());
    }
}
