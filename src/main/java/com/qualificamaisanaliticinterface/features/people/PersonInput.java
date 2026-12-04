package com.qualificamaisanaliticinterface.features.people;

import com.qualificamaisanaliticinterface.features.enuns.Disabilities;

import java.util.Set;

final class PersonInput {
    private PersonInput() {
    }

    static boolean isEmail(String email) {
        return email.matches("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+");
    }

    static boolean isPhone(String phone) {
        String number = phone.replaceAll("[\\s().-]", "");
        return number.matches("[1-9][0-9]{9,10}|\\+?55[1-9][0-9]{9,10}");
    }

    static boolean isDisabilitySelectionValid(Set<Disabilities> disabilities) {
        return disabilities.size() <= 1
                || !disabilities.contains(Disabilities.NONE) && !disabilities.contains(Disabilities.NO_DECLARATION);
    }
}
