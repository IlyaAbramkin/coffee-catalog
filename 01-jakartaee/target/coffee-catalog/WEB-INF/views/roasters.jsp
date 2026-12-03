<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:url var="stylesUrl" value="/styles.css"/>
<!doctype html>
<html lang="ru">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Обжарщики</title>
    <link rel="stylesheet" href="${stylesUrl}">
</head>
<body>
<%@ include file="navigation.jspf" %>
<h1>Обжарщики</h1>
<p><a href="${roastersUrl}?action=add">Добавить обжарщика</a></p>
<c:if test="${not empty error}">
    <p class="error"><c:out value="${error}"/></p>
</c:if>
<c:choose>
    <c:when test="${empty roasters}">
        <p>Обжарщиков пока нет.</p>
    </c:when>
    <c:otherwise>
        <table>
            <tr>
                <th>Название</th>
                <th>Город</th>
                <th>Страна</th>
                <th>Год основания</th>
                <th>Действия</th>
            </tr>
            <c:forEach var="roaster" items="${roasters}">
                <tr>
                    <td><c:out value="${roaster.name}"/></td>
                    <td><c:out value="${roaster.city}"/></td>
                    <td><c:out value="${roaster.country}"/></td>
                    <td>${roaster.foundedYear}</td>
                    <td>
                        <a href="${roastersUrl}?action=edit&amp;id=${roaster.id}">Редактировать</a>
                        <form class="delete-form" method="post" action="${roastersUrl}">
                            <input type="hidden" name="action" value="delete">
                            <input type="hidden" name="id" value="${roaster.id}">
                            <button type="submit">Удалить</button>
                        </form>
                    </td>
                </tr>
            </c:forEach>
        </table>
    </c:otherwise>
</c:choose>
</body>
</html>
