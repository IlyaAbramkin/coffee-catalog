<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:url var="stylesUrl" value="/styles.css"/>
<c:set var="title" value="${empty roaster.id ? 'Новый обжарщик' : 'Редактирование обжарщика'}"/>
<c:set var="submitted" value="${param.action eq 'save'}"/>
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
    <p><a href="${roastersUrl}?action=edit&amp;id=${roaster.id}">Открыть актуальную запись</a></p>
</c:if>
<form method="post" action="${roastersUrl}">
    <input type="hidden" name="action" value="save">
    <c:if test="${not empty roaster.id}">
        <input type="hidden" name="id" value="${roaster.id}">
        <input type="hidden" name="version" value="<c:out value="${submitted ? param.version : roaster.version}"/>">
    </c:if>
    <p>
        <label for="name">Название</label>
        <input id="name" name="name" required maxlength="120"
               value="<c:out value="${submitted ? param.name : roaster.name}"/>">
    </p>
    <p>
        <label for="city">Город</label>
        <input id="city" name="city" required maxlength="120"
               value="<c:out value="${submitted ? param.city : roaster.city}"/>">
    </p>
    <p>
        <label for="country">Страна</label>
        <input id="country" name="country" required maxlength="120"
               value="<c:out value="${submitted ? param.country : roaster.country}"/>">
    </p>
    <p>
        <label for="foundedYear">Год основания</label>
        <input id="foundedYear" name="foundedYear" type="number" min="1" max="9999" required
               <c:if test="${not empty foundedYearError}">aria-invalid="true" aria-describedby="foundedYear-error"</c:if>
               value="<c:out value="${submitted ? param.foundedYear : roaster.foundedYear}"/>">
        <c:if test="${not empty foundedYearError}">
            <span class="error" id="foundedYear-error"><c:out value="${foundedYearError}"/></span>
        </c:if>
    </p>
    <button type="submit">Сохранить</button>
    <a href="${roastersUrl}">Отмена</a>
</form>
</body>
</html>
