package org.tbk.electrum.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class AddressWithBalanceTest {

    @Test
    void itShouldParseAddressBalanceAndLabel() {
        AddressWithBalance value = AddressWithBalance.from(List.of("bcrt1qaddress", "0.00021", "'label'"));

        assertThat(value.getAddress(), is("bcrt1qaddress"));
        assertThat(value.getBalance(), is(TxoValue.of(21_000L)));
        assertThat(value.getLabel(), is(Optional.of("label")));
    }

    @Test
    void itShouldTreatMissingOrEmptyLabelAsAbsent() {
        assertThat(AddressWithBalance.from(List.of("bcrt1qaddress", "0.")).getLabel(), is(Optional.empty()));
        assertThat(AddressWithBalance.from(List.of("bcrt1qaddress", "0.", "''")).getLabel(), is(Optional.empty()));
    }

    @Test
    void itShouldUnquotePythonRepr() {
        assertThat(AddressWithBalance.toLabel("'label'"), is(Optional.of("label")));
        assertThat(AddressWithBalance.toLabel("\"it's\""), is(Optional.of("it's")));
        assertThat(AddressWithBalance.toLabel("'both \\' and \"'"), is(Optional.of("both ' and \"")));
        assertThat(AddressWithBalance.toLabel("'back\\\\slash'"), is(Optional.of("back\\slash")));
        assertThat(AddressWithBalance.toLabel("'line\\nbreak\\ttab'"), is(Optional.of("line\nbreak\ttab")));
        // CHECKSTYLE IGNORE AvoidEscapedUnicodeCharacters FOR NEXT 1 LINES
        assertThat(AddressWithBalance.toLabel("'\\x00\\u200b\\U0001f600'"), is(Optional.of("\u0000\u200b\uD83D\uDE00")));
        assertThat(AddressWithBalance.toLabel("'ünïcödé ₿'"), is(Optional.of("ünïcödé ₿")));
    }

    @Test
    void itShouldKeepUnquotedValuesAsIs() {
        assertThat(AddressWithBalance.toLabel("foo'"), is(Optional.of("foo'")));
        assertThat(AddressWithBalance.toLabel("'foo"), is(Optional.of("'foo")));
        assertThat(AddressWithBalance.toLabel("'"), is(Optional.of("'")));
    }

    @Test
    void itShouldNotFailOnTruncatedEscapes() {
        assertThat(AddressWithBalance.toLabel("'a\\'"), is(Optional.of("a\\")));
        assertThat(AddressWithBalance.toLabel("'a\\x4'"), is(Optional.of("a\\x4")));
    }
}
