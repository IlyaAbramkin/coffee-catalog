package coffee.catalog.web;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.RoastLevel;
import coffee.catalog.model.Roaster;
import coffee.catalog.service.CatalogConflictException;
import coffee.catalog.service.CatalogException;
import coffee.catalog.service.CoffeeSortService;
import coffee.catalog.service.RoasterService;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Objects;

@WebServlet("/coffee-sorts")
public class CoffeeSortServlet extends HttpServlet {
    @EJB
    private CoffeeSortService service;

    @EJB
    private RoasterService roasterService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String action = request.getParameter("action");
        if (action == null) {
            showList(request, response);
        } else if ("add".equals(action)) {
            showForm(request, response, null);
        } else if ("edit".equals(action)) {
            try {
                CoffeeSort coffeeSort = service.find(Long.valueOf(request.getParameter("id")));
                if (coffeeSort == null) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                showForm(request, response, coffeeSort);
            } catch (NumberFormatException e) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            }
        } else {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String action = request.getParameter("action");
        String id = request.getParameter("id");
        try {
            if ("save".equals(action)) {
                CoffeeSort coffeeSort = new CoffeeSort();
                Long expectedVersion = null;
                if (id != null && !id.isEmpty()) {
                    coffeeSort.setId(Long.valueOf(id));
                    expectedVersion = Long.valueOf(request.getParameter("version"));
                }
                save(request, response, coffeeSort, expectedVersion);
            } else if ("delete".equals(action)) {
                delete(request, response, Long.valueOf(id));
            } else {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            }
        } catch (NumberFormatException e) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void save(HttpServletRequest request, HttpServletResponse response, CoffeeSort coffeeSort,
                      Long expectedVersion)
            throws ServletException, IOException {
        coffeeSort.setName(request.getParameter("name"));
        coffeeSort.setOriginRegion(request.getParameter("originRegion"));
        try {
            String stock = Objects.toString(request.getParameter("stock"), "");
            coffeeSort.setStock(new BigDecimal(stock).intValueExact());
        } catch (NumberFormatException | ArithmeticException e) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            request.setAttribute("stockError", "Введите остаток целым числом от 0 до 2147483647.");
            showForm(request, response, coffeeSort);
            return;
        }

        String error;
        int status = HttpServletResponse.SC_BAD_REQUEST;
        try {
            coffeeSort.setRoastLevel(RoastLevel.valueOf(Objects.toString(request.getParameter("roastLevel"), "")));
            coffeeSort.setPrice(new BigDecimal(Objects.toString(request.getParameter("price"), "")));
            Roaster roaster = new Roaster();
            roaster.setId(Long.valueOf(request.getParameter("roasterId")));
            coffeeSort.setRoaster(roaster);
            service.save(coffeeSort, expectedVersion);
            response.sendRedirect(request.getContextPath() + "/coffee-sorts");
            return;
        } catch (CatalogConflictException e) {
            error = e.getMessage();
            status = HttpServletResponse.SC_CONFLICT;
            request.setAttribute("editConflict", true);
        } catch (CatalogException e) {
            error = e.getMessage();
        } catch (IllegalArgumentException e) {
            error = "Проверьте степень обжарки, цену и обжарщика.";
        }
        response.setStatus(status);
        request.setAttribute("error", error);
        showForm(request, response, coffeeSort);
    }

    private void delete(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        try {
            service.delete(id);
            response.sendRedirect(request.getContextPath() + "/coffee-sorts");
        } catch (CatalogException e) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            request.setAttribute("error", e.getMessage());
            showList(request, response);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setAttribute("coffeeSorts", service.findAll());
        request.getRequestDispatcher("/WEB-INF/views/coffee-sorts.jsp").forward(request, response);
    }

    private void showForm(HttpServletRequest request, HttpServletResponse response, CoffeeSort coffeeSort)
            throws ServletException, IOException {
        request.setAttribute("coffeeSort", coffeeSort);
        request.setAttribute("roasters", roasterService.findAll());
        request.setAttribute("roastLevels", RoastLevel.values());
        request.getRequestDispatcher("/WEB-INF/views/coffee-sort-form.jsp").forward(request, response);
    }
}
