package fr.ece.identity_service.configs.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import org.junit.jupiter.api.Test;

/** Tests unitaires de la normalisation unique des coordonnées ({@code WP-ID-019}). */
class ContactNormalizerTest {

  @Test
  void shouldNormalizeEmailTrimAndLowercase() {
    assertThat(ContactNormalizer.normalizeEmail("  Alice@Example.COM "))
        .isEqualTo("alice@example.com");
    assertThat(ContactNormalizer.normalizeEmail(null)).isNull();
  }

  @Test
  void shouldNormalizePhoneKeepingLeadingPlusAndDigitsOnly() {
    assertThat(ContactNormalizer.normalizePhone("+33 6 11 22 33 44")).isEqualTo("+33611223344");
    assertThat(ContactNormalizer.normalizePhone("06.11.22.33.44")).isEqualTo("0611223344");
    assertThat(ContactNormalizer.normalizePhone("  +1 (555) 123-4567 ")).isEqualTo("+15551234567");
    assertThat(ContactNormalizer.normalizePhone("")).isNull();
    assertThat(ContactNormalizer.normalizePhone("   ")).isNull();
    assertThat(ContactNormalizer.normalizePhone(null)).isNull();
  }

  @Test
  void shouldRejectPhoneWithTooFewOrTooManyDigits() {
    assertThatThrownBy(() -> ContactNormalizer.normalizePhone("12345"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));
    assertThatThrownBy(() -> ContactNormalizer.normalizePhone("+1234567890123456"))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> ContactNormalizer.normalizePhone("abc"))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void shouldNormalizePersonNameTrimAndCollapseSpaces() {
    assertThat(ContactNormalizer.normalizePersonName("  Alice   Marie  ")).isEqualTo("Alice Marie");
    assertThat(ContactNormalizer.normalizePersonName(null)).isNull();
  }

  @Test
  void shouldValidateNormalizedEmailFormat() {
    assertThat(ContactNormalizer.isValidEmail("a@b.co")).isTrue();
    assertThat(ContactNormalizer.isValidEmail("not-an-email")).isFalse();
    assertThat(ContactNormalizer.isValidEmail(null)).isFalse();
  }
}
