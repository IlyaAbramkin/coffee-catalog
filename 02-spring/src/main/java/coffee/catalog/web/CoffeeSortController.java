package coffee.catalog.web;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.RoastLevel;
import coffee.catalog.service.CatalogConflictException;
import coffee.catalog.service.CatalogException;
import coffee.catalog.service.CatalogFieldException;
import coffee.catalog.service.CoffeeSortService;
import coffee.catalog.service.RoasterService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class CoffeeSortController {
    private final CoffeeSortService service;
    private final RoasterService roasterService;

    public CoffeeSortController(CoffeeSortService service, RoasterService roasterService) {
        this.service = service;
        this.roasterService = roasterService;
    }

    @InitBinder("coffeeSortForm")
    public void bindCoffeeSort(WebDataBinder binder) {
        binder.setAllowedFields("id", "version", "name", "originRegion", "roastLevel", "price", "stock", "roasterId");
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/coffee-sorts";
    }

    @GetMapping(value = "/coffee-sorts", params = "!action")
    public String list(Model model) {
        model.addAttribute("coffeeSorts", service.findAll());
        return "coffee-sorts";
    }

    @GetMapping(value = "/coffee-sorts", params = "action=add")
    public String add(Model model) {
        model.addAttribute("coffeeSortForm", new CoffeeSortForm());
        return form(model);
    }

    @GetMapping(value = "/coffee-sorts", params = "action=edit")
    public String edit(@RequestParam("id") Long id, Model model) {
        CoffeeSort coffeeSort = service.find(id);
        if (coffeeSort == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("coffeeSortForm", CoffeeSortForm.from(coffeeSort));
        return form(model);
    }

    @PostMapping(value = "/coffee-sorts", params = "action=save")
    public String save(@ModelAttribute("coffeeSortForm") CoffeeSortForm submittedForm, BindingResult binding,
                       Model model, HttpServletResponse response) {
        if (submittedForm.getStock() == null && !binding.hasFieldErrors("stock")) {
            binding.rejectValue("stock", "required", "Укажите остаток на складе.");
        }
        if (submittedForm.getId() == null && submittedForm.getVersion() != null && !binding.hasFieldErrors("id")) {
            binding.rejectValue("id", "required", "Некорректный идентификатор записи. Откройте форму заново.");
        }

        int status = HttpServletResponse.SC_BAD_REQUEST;
        if (!binding.hasErrors()) {
            try {
                service.save(submittedForm.toCoffeeSort(), submittedForm.getRoasterId(), submittedForm.getVersion());
                return "redirect:/coffee-sorts";
            } catch (CatalogConflictException e) {
                status = HttpServletResponse.SC_CONFLICT;
                model.addAttribute("error", e.getMessage());
                model.addAttribute("editConflict", true);
            } catch (CatalogFieldException e) {
                binding.rejectValue(e.getField(), "invalid", e.getMessage());
            }
        }
        response.setStatus(status);
        return form(model);
    }

    @PostMapping(value = "/coffee-sorts", params = "action=delete")
    public String delete(@RequestParam("id") Long id, Model model, HttpServletResponse response) {
        try {
            service.delete(id);
            return "redirect:/coffee-sorts";
        } catch (CatalogException e) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            model.addAttribute("error", e.getMessage());
            return list(model);
        }
    }

    private String form(Model model) {
        model.addAttribute("roasters", roasterService.findAll());
        model.addAttribute("roastLevels", RoastLevel.values());
        return "coffee-sort-form";
    }
}
