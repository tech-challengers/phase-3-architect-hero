package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.messaging.event.AddressPayload;

import java.util.ArrayList;
import java.util.List;

final class AddressFormatter {

    private AddressFormatter() {
    }

    /** Ex.: {@code Rua A, 10, Sala 2 - Centro, São Paulo/SP, CEP 01001000}. */
    static String format(AddressPayload address) {
        if (address == null) {
            return null;
        }
        List<String> street = new ArrayList<>();
        add(street, address.street());
        add(street, address.number());
        add(street, address.complement());
        List<String> city = new ArrayList<>();
        add(city, address.city());
        String cityText = String.join("/", address.state() == null
                ? city : append(city, address.state().name()));
        List<String> parts = new ArrayList<>();
        add(parts, String.join(", ", street));
        StringBuilder text = new StringBuilder(String.join("", parts));
        appendWithSeparator(text, " - ", address.neighborhood());
        appendWithSeparator(text, ", ", cityText);
        if (address.zipCode() != null && !address.zipCode().isBlank()) {
            appendWithSeparator(text, ", ", "CEP " + address.zipCode());
        }
        return text.isEmpty() ? null : text.toString();
    }

    private static List<String> append(List<String> list, String value) {
        List<String> copy = new ArrayList<>(list);
        copy.add(value);
        return copy;
    }

    private static void add(List<String> list, String value) {
        if (value != null && !value.isBlank()) {
            list.add(value.trim());
        }
    }

    private static void appendWithSeparator(StringBuilder text, String separator, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (!text.isEmpty()) {
            text.append(separator);
        }
        text.append(value.trim());
    }
}
