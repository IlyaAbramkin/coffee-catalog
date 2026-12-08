package coffee.catalog.web;

import coffee.catalog.model.Roaster;
import coffee.catalog.service.CatalogConflictException;
import coffee.catalog.service.CatalogException;
import coffee.catalog.service.CatalogFieldException;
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
public class RoasterController {
    private final RoasterService service;

    public RoasterController(RoasterService service) {
        this.service = service;
    }

    @InitBinder("roasterForm")
    public void bindRoaster(WebDataBinder binder) {
        binder.setAllowedFields("id", "version", "name", "city", "country", "foundedYear");
    }

    @GetMapping(value = "/roasters", params = "!action")
    public String list(Model model) {
        model.addAttribute("roasters", service.findAll());
        return "roasters";
    }

    @GetMapping(value = "/roasters", params = "action=add")
    public String add(Model model) {
        model.addAttribute("roasterForm", new RoasterForm());
        return "roaster-form";
    }

    @GetMapping(value = "/roasters", params = "action=edit")
    public String edit(@RequestParam("id") Long id, Model model) {
        Roaster roaster = service.find(id);
        if (roaster == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("roasterForm", RoasterForm.from(roaster));
        return "roaster-form";
    }

    @PostMapping(value = "/roasters", params = "action=save")
    public String save(@ModelAttribute("roasterForm") RoasterForm form, BindingResult binding,
                       Model model, HttpServletResponse response) {
        if (form.getFoundedYear() == null && !binding.hasFieldErrors("foundedYear")) {
            binding.rejectValue("foundedYear", "required", "Укажите год основания.");
        }
        if (form.getId() == null && form.getVersion() != null && !binding.hasFieldErrors("id")) {
            binding.rejectValue("id", "required", "Некорректный идентификатор записи. Откройте форму заново.");
        }

        int status = HttpServletResponse.SC_BAD_REQUEST;
        if (!binding.hasErrors()) {
            try {
                service.save(form.toRoaster(), form.getVersion());
                return "redirect:/roasters";
            } catch (CatalogConflictException e) {
                status = HttpServletResponse.SC_CONFLICT;
                model.addAttribute("error", e.getMessage());
                model.addAttribute("editConflict", true);
            } catch (CatalogFieldException e) {
                binding.rejectValue(e.getField(), "invalid", e.getMessage());
            }
        }
        response.setStatus(status);
        return "roaster-form";
    }

    @PostMapping(value = "/roasters", params = "action=delete")
    public String delete(@RequestParam("id") Long id, Model model, HttpServletResponse response) {
        try {
            service.delete(id);
            return "redirect:/roasters";
        } catch (CatalogException e) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            model.addAttribute("error", e.getMessage());
            return list(model);
        }
    }
}
