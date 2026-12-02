package community.facility;

import community.common.location.controller.LocationSearchController;
import community.facility.bunker.controller.BunkerController;
import community.facility.library.controller.LibraryController;
import community.facility.medical.controller.MedicalController;
import community.facility.parking.controller.ParkingController;
import community.facility.restroom.controller.RestroomController;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Method;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FacilityCoordinateValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void facilitySearchControllersValidateCoordinatesBeforeServiceCall() throws Exception {
        assertInvalid(new ParkingController(null),
                ParkingController.class.getMethod("searchLots", double.class, double.class, double.class, boolean.class, String.class, String.class, int.class),
                91d, 127d, 3d, false, null, "distance", 50);
        assertInvalid(new RestroomController(null),
                RestroomController.class.getMethod("searchLots", double.class, double.class, double.class, String.class, String.class, String.class, int.class),
                37d, 181d, 3d, "all", null, "distance", 50);
        assertInvalid(new LibraryController(null),
                LibraryController.class.getMethod("searchLots", double.class, double.class, double.class, int.class),
                -91d, 127d, 3d, 50);
        assertInvalid(new BunkerController(null),
                BunkerController.class.getMethod("searchLots", double.class, double.class, double.class, int.class),
                37d, -181d, 3d, 50);
        assertInvalid(new MedicalController(null),
                MedicalController.class.getMethod("searchLots", double.class, double.class, double.class, int.class),
                91d, 181d, 3d, 50);
    }

    @Test
    void commonNearbyPlaceSearchValidatesCoordinatesBeforeServiceCall() throws Exception {
        assertInvalid(new LocationSearchController(null),
                LocationSearchController.class.getMethod("nearbyPlaces", double.class, double.class, double.class, String.class, int.class),
                91d, 127d, 3d, null, 20);
    }

    @Test
    void medicalLotDetailRejectsNonPositiveIdBeforeServiceCall() throws Exception {
        assertInvalid(new MedicalController(null),
                MedicalController.class.getMethod("getLotDetail", Long.class),
                0L);
    }

    private void assertInvalid(Object target, Method method, Object... params) {
        Set<ConstraintViolation<Object>> violations = validator.forExecutables()
                .validateParameters(target, method, params);
        assertThat(violations).isNotEmpty();
    }
}
