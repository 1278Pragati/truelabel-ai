package com.truelabelai.truelabel_ai.dto.response;

import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.model.Composition;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Assessment of whether product nutrition, composition, and ingredients are completely captured")
public class DataCompleteness {

    public enum Status {
        COMPLETE,
        PARTIAL
    }

    @Schema(description = "Completeness status (COMPLETE or PARTIAL)", example = "COMPLETE")
    private Status status;

    @Schema(description = "Indicates whether allergen information could be verified based on ingredients presence", example = "true")
    private boolean allergenInfoVerified;

    @Schema(description = "List of fields that are missing or empty", example = "[\"ingredients\", \"energyKcal\"]")
    private List<String> missingFields;

    @Schema(description = "Actionable hint on how to complete product data if PARTIAL", example = "Product details are incomplete. Consider uploading a label image to POST /api/v1/products/barcode/737628064502/label-image to complete the product information.")
    private String hint;

    public static DataCompleteness compute(Product product) {
        List<String> missing = new ArrayList<>();

        boolean allergenInfoVerified = product.getIngredients() != null && !product.getIngredients().isEmpty();
        if (!allergenInfoVerified) {
            missing.add("ingredients");
        }

        Composition comp = product.getComposition();
        if (comp == null) {
            missing.add("composition");
            missing.add("energyKcal");
            missing.add("sugar");
            missing.add("totalFat");
            missing.add("saturatedFat");
            missing.add("sodium");
            missing.add("protein");
            missing.add("carbohydrates");
        } else {
            if (comp.getEnergyKcal() == null) {
                missing.add("energyKcal");
            }
            if (comp.getTotalSugarG() == null && comp.getAddedSugarG() == null) {
                missing.add("sugar");
            }
            if (comp.getTotalFatG() == null) {
                missing.add("totalFat");
            }
            if (comp.getSaturatedFatG() == null) {
                missing.add("saturatedFat");
            }
            if (comp.getSodiumMg() == null) {
                missing.add("sodium");
            }
            if (comp.getProteinG() == null) {
                missing.add("protein");
            }
            if (comp.getCarbohydratesG() == null) {
                missing.add("carbohydrates");
            }
            if (!hasAnyCompositionValues(comp)) {
                if (!missing.contains("composition")) {
                    missing.add("composition");
                }
            }
        }

        if (missing.isEmpty()) {
            return DataCompleteness.builder()
                    .status(Status.COMPLETE)
                    .allergenInfoVerified(allergenInfoVerified)
                    .missingFields(List.of())
                    .hint(null)
                    .build();
        } else {
            String hint;
            if (product.getBarcode() != null && !product.getBarcode().isBlank()) {
                hint = "Product details are incomplete. Consider uploading a label image to POST /api/v1/products/barcode/"
                        + product.getBarcode().trim() + "/label-image to complete the product information.";
            } else {
                hint = "Product details are incomplete. Consider uploading a label image to complete the product information.";
            }
            return DataCompleteness.builder()
                    .status(Status.PARTIAL)
                    .allergenInfoVerified(allergenInfoVerified)
                    .missingFields(missing)
                    .hint(hint)
                    .build();
        }
    }

    public static boolean isComplete(Product product) {
        return compute(product).getStatus() == Status.COMPLETE;
    }

    private static boolean hasAnyCompositionValues(Composition comp) {
        if (comp == null) return false;
        if (comp.getServingsPerPackage() != null) return true;
        if (comp.getEnergyKcal() != null) return true;
        if (comp.getProteinG() != null) return true;
        if (comp.getCarbohydratesG() != null) return true;
        if (comp.getTotalSugarG() != null) return true;
        if (comp.getAddedSugarG() != null) return true;
        if (comp.getTotalFatG() != null) return true;
        if (comp.getSaturatedFatG() != null) return true;
        if (comp.getTransFatG() != null) return true;
        if (comp.getFibreG() != null) return true;
        if (comp.getSodiumMg() != null) return true;
        if (comp.getAdditionalNutrients() != null && !comp.getAdditionalNutrients().isEmpty()) return true;
        return false;
    }
}
