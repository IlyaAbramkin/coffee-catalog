<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:url var="stylesUrl" value="/styles.css"/>
<c:set var="title" value="${empty coffeeSort.id ? 'Новый сорт кофе' : 'Редактирование сорта кофе'}"/>
<c:set var="submitted" value="${param.action eq 'save'}"/>
<c:set var="selectedRoast" value="${submitted ? param.roastLevel : coffeeSort.roastLevel}"/>
<c:set var="selectedRoaster" value="${submitted ? param.roasterId : coffeeSort.roaster.id}"/>
<!doctype html>
<html lang="ru">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>${title}</title>
    <link rel="stylesheet" href="${stylesUrl}">
</head>
<body>
<%@ include file="navigation.jspf" %>
<h1>${title}</h1>
<c:if test="${not empty error}">
    <p class="error"><c:out value="${error}"/></p>
</c:if>
<c:if test="${editConflict}">
    <p><a href="${coffeeSortsUrl}?action=edit&amp;id=${coffeeSort.id}">Открыть актуальную запись</a></p>
</c:if>
<c:choose>
    <c:when test="${empty roasters}">
        <p>Сначала <a href="${roastersUrl}?action=add">добавьте обжарщика</a>.</p>
    </c:when>
    <c:otherwise>
        <form method="post" action="${coffeeSortsUrl}">
            <input type="hidden" name="action" value="save">
            <c:if test="${not empty coffeeSort.id}">
                <input type="hidden" name="id" value="${coffeeSort.id}">
                <input type="hidden" name="version"
                       value="<c:out value="${submitted ? param.version : coffeeSort.version}"/>">
            </c:if>
            <p>
                <label for="name">Название</label>
                <input id="name" name="name" required maxlength="120"
                       value="<c:out value="${submitted ? param.name : coffeeSort.name}"/>">
            </p>
            <p>
                <label for="originRegion">Регион происхождения</label>
                <input id="originRegion" name="originRegion" required maxlength="120"
                       value="<c:out value="${submitted ? param.originRegion : coffeeSort.originRegion}"/>">
            </p>
            <p>
                <label for="roastLevel">Степень обжарки</label>
                <select id="roastLevel" name="roastLevel" required>
                    <option value="">Выберите степень обжарки</option>
                    <c:forEach var="level" items="${roastLevels}">
                        <option value="${level}"
                                ${not empty selectedRoast and level.toString() eq selectedRoast.toString() ? 'selected' : ''}>
                            ${level.label}
                        </option>
                    </c:forEach>
                </select>
            </p>
            <p>
                <label for="price">Цена</label>
                <input id="price" name="price" type="number" min="0" max="99999999.99" step="0.01" required
                       value="<c:out value="${submitted ? param.price : coffeeSort.price}"/>">
            </p>
            <p>
                <label for="stock">Остаток, пачек</label>
                <input id="stock" name="stock" type="number" min="0" max="2147483647" required
                       <c:if test="${not empty stockError}">aria-invalid="true" aria-describedby="stock-error"</c:if>
                       value="<c:out value="${submitted ? param.stock : coffeeSort.stock}"/>">
                <c:if test="${not empty stockError}">
                    <span class="error" id="stock-error"><c:out value="${stockError}"/></span>
                </c:if>
            </p>
            <p>
                <label for="roasterId">Обжарщик</label>
                <select id="roasterId" name="roasterId" required>
                    <option value="">Выберите обжарщика</option>
                    <c:forEach var="roaster" items="${roasters}">
                        <option value="${roaster.id}"
                                ${not empty selectedRoaster and roaster.id.toString() eq selectedRoaster.toString() ? 'selected' : ''}>
                            <c:out value="${roaster.name}"/>
                        </option>
                    </c:forEach>
                </select>
            </p>
            <button type="submit">Сохранить</button>
            <a href="${coffeeSortsUrl}">Отмена</a>
        </form>
    </c:otherwise>
</c:choose>
</body>
</html>
