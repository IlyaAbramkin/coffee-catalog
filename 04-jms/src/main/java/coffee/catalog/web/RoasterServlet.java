package coffee.catalog.web;

import coffee.catalog.model.Roaster;
import coffee.catalog.service.CatalogConflictException;
import coffee.catalog.service.CatalogException;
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

@WebServlet("/roasters")
public class RoasterServlet extends HttpServlet {
    @EJB
    private RoasterService service;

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
                Roaster roaster = service.find(Long.valueOf(request.getParameter("id")));
                if (roaster == null) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                showForm(request, response, roaster);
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
                Roaster roaster = new Roaster();
                Long expectedVersion = null;
                if (id != null && !id.isEmpty()) {
                    roaster.setId(Long.valueOf(id));
                    expectedVersion = Long.valueOf(request.getParameter("version"));
                }
                save(request, response, roaster, expectedVersion);
            } else if ("delete".equals(action)) {
                delete(request, response, Long.valueOf(id));
            } else {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            }
        } catch (NumberFormatException e) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void save(HttpServletRequest request, HttpServletResponse response, Roaster roaster,
                      Long expectedVersion)
            throws ServletException, IOException {
        roaster.setName(request.getParameter("name"));
        roaster.setCity(request.getParameter("city"));
        roaster.setCountry(request.getParameter("country"));
        try {
            String year = Objects.toString(request.getParameter("foundedYear"), "");
            roaster.setFoundedYear(new BigDecimal(year).intValueExact());
        } catch (NumberFormatException | ArithmeticException e) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            request.setAttribute("foundedYearError", "Введите год основания целым числом от 1 до 9999.");
            showForm(request, response, roaster);
            return;
        }

        String error;
        int status = HttpServletResponse.SC_BAD_REQUEST;
        try {
            service.save(roaster, expectedVersion);
            response.sendRedirect(request.getContextPath() + "/roasters");
            return;
        } catch (CatalogConflictException e) {
            error = e.getMessage();
            status = HttpServletResponse.SC_CONFLICT;
            request.setAttribute("editConflict", true);
        } catch (CatalogException e) {
            error = e.getMessage();
        }
        response.setStatus(status);
        request.setAttribute("error", error);
        showForm(request, response, roaster);
    }

    private void delete(HttpServletRequest request, HttpServletResponse response, Long id)
            throws ServletException, IOException {
        try {
            service.delete(id);
            response.sendRedirect(request.getContextPath() + "/roasters");
        } catch (CatalogException e) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            request.setAttribute("error", e.getMessage());
            showList(request, response);
        }
    }

    private void showList(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setAttribute("roasters", service.findAll());
        request.getRequestDispatcher("/WEB-INF/views/roasters.jsp").forward(request, response);
    }

    private void showForm(HttpServletRequest request, HttpServletResponse response, Roaster roaster)
            throws ServletException, IOException {
        request.setAttribute("roaster", roaster);
        request.getRequestDispatcher("/WEB-INF/views/roaster-form.jsp").forward(request, response);
    }
}
